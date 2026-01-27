package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.aspect.MonitoringAspect;
import com.mobilemoney.walletservice.client.UserServiceClient;
import com.mobilemoney.walletservice.dto.*;
import com.mobilemoney.walletservice.entity.*;
import com.mobilemoney.walletservice.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class UniversalTransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final AgentCommissionRepository agentCommissionRepository;
    private final PlatformEarningsRepository platformEarningsRepository;
    private final FeeCalculationService feeCalculationService;
    private final UserServiceClient userServiceClient;
    private final MonitoringAspect monitoringAspect;
    private final WalletService walletService;

    // TYPES DE TRANSACTION STANDARDISÉS
    private static final String TYPE_PAIEMENT_MARCHAND = "paiement_marchand";
    private static final String TYPE_CASH_IN = "cash_in";
    private static final String TYPE_CASH_OUT = "cash_out";
    private static final String TYPE_RETRAIT_CLIENT = "retrait_client";
    private static final String TYPE_TRANSFERT_CLIENT = "transfert_client";
    private static final String TYPE_TRANSFERT_AGENT = "transfert_agent";
    private static final String TYPE_TRANSFERT_MARCHAND = "transfert_marchand";

    private String determineTransactionTypeForValidation(String senderRole, String receiverRole) {
        return determineTransactionType(senderRole, receiverRole);
    }

    // VALIDATION DU RECEIVER - CORRECTION APPLIQUÉE
    public TransactionValidationResponse validateReceiver(TransactionValidationRequest request) {
        log.info("🔍 Validation receiver: {} pour {}", request.receiverCode(), request.transactionType());

        // Récupérer les infos du receiver depuis User Service
        UserProfileResponse receiver = findUserByCode(request.receiverCode());

        if (receiver == null) {
            throw new ReceiverNotFoundException("Receiver non trouvé: " + request.receiverCode());
        }

        // Vérifier que l'utilisateur est actif
        if (!Boolean.TRUE.equals(receiver.isActive())) {
            throw new InvalidTransactionException("Le receiver n'est pas actif: " + request.receiverCode());
        }

        // Déterminer le type de transaction
        String senderRole = getCurrentUserRole();
        String transactionType = determineTransactionType(senderRole, receiver.role());

        // Calculer les frais selon le type de transaction
        BigDecimal fees = feeCalculationService.calculateFeesFromDatabase(transactionType, request.amount());

        // CORRECTION : Calculer netAmount selon le type de transaction
        BigDecimal netAmount;
        BigDecimal totalDebit = request.amount().add(fees);

        // Logique corrigée :
        // - Pour les transferts entre mêmes rôles et paiements marchands, le receiver reçoit le montant complet
        // - Pour les cash-in, le receiver reçoit montant - frais
        // - Pour les cash-out/retrait, le receiver (agent) reçoit le montant complet

        if (transactionType.startsWith("transfert_") ||
                TYPE_PAIEMENT_MARCHAND.equals(transactionType)) {
            // Transferts standard : receiver reçoit le montant complet
            netAmount = request.amount();
        } else if (TYPE_CASH_IN.equals(transactionType)) {
            // Cash-In : receiver reçoit montant - frais
            netAmount = request.amount().subtract(fees);
        } else if (TYPE_CASH_OUT.equals(transactionType) || TYPE_RETRAIT_CLIENT.equals(transactionType)) {
            // Cash-Out/Retrait : agent reçoit le montant complet
            netAmount = request.amount();
        } else {
            // Par défaut
            netAmount = request.amount();
        }

        log.info("✅ Validation - Type: {}, Montant: {}, Frais: {}, Net: {}, TotalDébit: {}",
                transactionType, request.amount(), fees, netAmount, totalDebit);

        return new TransactionValidationResponse(
                receiver.username(), // receiverName
                receiver.role(),     // receiverType
                request.amount(),    // amount
                fees,               // fees
                netAmount,          // netAmount CORRIGÉ
                totalDebit,         // totalDebit
                receiver.phone(),   // receiverPhone
                "Validation réussie" // message
        );
    }

    // TRANSACTION UNIVERSELLE - CORRIGÉE AVEC NOUVELLE LOGIQUE
    @Transactional
    public TransactionResponse processUniversalTransfer(UniversalTransferRequest request, Long senderId) {
        Transaction transaction = null;

        try {
            log.info("🔄 Début transfert universel: {} BIF de {} vers {}",
                    request.amount(), senderId, request.receiverCode());

            // 1. VALIDATION DU RECEIVER
            UserProfileResponse receiver = findUserByCode(request.receiverCode());
            if (receiver == null) {
                throw new ReceiverNotFoundException("Receiver non trouvé: " + request.receiverCode());
            }

            // 2. VALIDATION DES RÔLES - MÊME LOGIQUE QUE MARCHAND À MARCHAND
            validateRoleRestrictionsForTransfer(senderId, receiver);

            // 3. VALIDATION DU SOLDE ET PIN AVANT TOUTE OPÉRATION
            String senderRole = getCurrentUserRole();
            String transactionType = determineTransactionType(senderRole, receiver.role());

            // CORRECTION: Calcul des frais AVANT la validation
            BigDecimal fees = calculateFees(transactionType, request.amount());
            BigDecimal totalDebit = request.amount().add(fees);

            // CORRECTION: Valider avec totalDebit (montant + frais)
            validateBalanceAndPIN(senderId, totalDebit, request.pin(), receiver.role());

            log.info("💰 Calcul frais: Type={}, Montant={}, Frais={}, TotalDébit={}",
                    transactionType, request.amount(), fees, totalDebit);

            // 4. CRÉATION DE LA TRANSACTION (statut: pending)
            transaction = createTransaction(
                    senderId,
                    receiver.idUser(),
                    transactionType,
                    request.amount(),
                    fees,
                    BigDecimal.ZERO, // commission calculée après
                    BigDecimal.ZERO, // part plateforme calculée après
                    getAgentIdIfApplicable(senderRole, receiver.role(), senderId, receiver.idUser()),
                    request.description()
            );

            // 5. EXÉCUTION DU TRANSFERT (atomique)
            // CORRECTION IMPORTANTE: Le receiver reçoit le montant COMPLET
            executeAtomicTransfer(senderId, receiver.idUser(), request.amount(), totalDebit);

            // 6. CALCUL ET DISTRIBUTION DES COMMISSIONS
            BigDecimal agentCommission = calculateAgentCommission(fees, transactionType);
            BigDecimal platformShare = calculatePlatformShare(fees, agentCommission);

            // Mise à jour de la transaction avec les commissions
            updateTransactionCommissions(transaction, agentCommission, platformShare);

            // Distribution des commissions
            distributeCommissions(transaction, agentCommission, platformShare);

            // 7. MISE À JOUR FINALE DU STATUT
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Transfert universel réussi: Transaction ID: {}, Montant: {} BIF",
                    savedTransaction.getIdTransaction(), request.amount());

            // CORRECTION: Le montant net dans la réponse est le montant complet (ce que receiver reçoit)
            return mapToTransactionResponse(savedTransaction, getPhone(senderId), receiver.phone(),
                    getAgentPhone(savedTransaction.getIdAgentImplique()));

        } catch (Exception e) {
            log.error("❌ Échec transfert universel: {}", e.getMessage());

            // 8. GESTION D'ÉCHEC - Marquer la transaction comme failed
            if (transaction != null) {
                try {
                    transaction.setStatus("failed");
                    transactionRepository.save(transaction);
                    log.warn("⚠️ Transaction marquée comme failed: {}", transaction.getIdTransaction());
                } catch (Exception ex) {
                    log.error("❌ Impossible de marquer la transaction comme failed: {}", ex.getMessage());
                }
            }

            throw e;
        } finally {
            monitoringAspect.recordTransactionVolume(request.amount().doubleValue());
        }
    }

    /**
     * PAIEMENT MARCHAND - Client → Marchand
     */
    @Transactional
    public TransactionResponse processPayment(UniversalTransferRequest request, Long senderId) {
        Transaction transaction = null;

        try {
            log.info("🛒 Début paiement marchand: {} BIF de {} vers {}",
                    request.amount(), senderId, request.receiverCode());

            // 1. VALIDATION DU RECEIVER (doit être un marchand)
            UserProfileResponse receiver = findUserByCode(request.receiverCode());
            if (receiver == null) {
                throw new ReceiverNotFoundException("Marchand non trouvé: " + request.receiverCode());
            }

            // 2. VALIDATION SPÉCIFIQUE PAIEMENT MARCHAND
            if (!"marchand".equals(receiver.role())) {
                throw new InvalidTransactionException("Le receiver doit être un marchand pour un paiement. Receiver: " + receiver.role());
            }

            String senderRole = getCurrentUserRole();
            if (!"client".equals(senderRole)) {
                throw new InvalidTransactionException("Seuls les clients peuvent effectuer des paiements marchands. Sender: " + senderRole);
            }

            // 3. CALCUL DES FRAIS AVANT VALIDATION
            BigDecimal fees = calculateFees(TYPE_PAIEMENT_MARCHAND, request.amount());
            BigDecimal totalDebit = request.amount().add(fees);

            // CORRECTION: Validation avec totalDebit
            validateBalanceAndPIN(senderId, totalDebit, request.pin(), receiver.role());

            log.info("💰 Calcul frais paiement: Montant={}, Frais={}, TotalDébit={}",
                    request.amount(), fees, totalDebit);

            // 4. CRÉATION DE LA TRANSACTION (type: paiement_marchand)
            transaction = createTransaction(
                    senderId,
                    receiver.idUser(),
                    TYPE_PAIEMENT_MARCHAND,
                    request.amount(),
                    fees,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    getAgentIdIfApplicable(senderRole, receiver.role(), senderId, receiver.idUser()),
                    "Paiement: " + request.description()
            );

            // 5. EXÉCUTION DU TRANSFERT
            // CORRECTION: Receiver reçoit le montant complet
            executeAtomicTransfer(senderId, receiver.idUser(), request.amount(), totalDebit);

            // 6. CALCUL ET DISTRIBUTION DES COMMISSIONS
            BigDecimal agentCommission = calculateAgentCommission(fees, TYPE_PAIEMENT_MARCHAND);
            BigDecimal platformShare = calculatePlatformShare(fees, agentCommission);

            updateTransactionCommissions(transaction, agentCommission, platformShare);
            distributeCommissions(transaction, agentCommission, platformShare);

            // 7. MISE À JOUR FINALE
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Paiement marchand réussi: Transaction ID: {}, Montant: {} BIF",
                    savedTransaction.getIdTransaction(), request.amount());

            return mapToTransactionResponse(savedTransaction, getPhone(senderId), receiver.phone(),
                    getAgentPhone(savedTransaction.getIdAgentImplique()));

        } catch (Exception e) {
            log.error("❌ Échec paiement marchand: {}", e.getMessage());

            if (transaction != null) {
                try {
                    transaction.setStatus("failed");
                    transactionRepository.save(transaction);
                } catch (Exception ex) {
                    log.error("❌ Impossible de marquer la transaction comme failed: {}", ex.getMessage());
                }
            }

            throw e;
        } finally {
            monitoringAspect.recordTransactionVolume(request.amount().doubleValue());
        }
    }

    /**
     * VALIDATION DES RESTRICTIONS DE RÔLE POUR TRANSFERT UNIVERSEL
     * Client→Client, Agent→Agent, Marchand→Marchand uniquement
     */
    private void validateRoleRestrictionsForTransfer(Long senderId, UserProfileResponse receiver) {
        String senderRole = getCurrentUserRole();
        String receiverRole = receiver.role();

        log.info("🔒 Validation rôles transfert: {} → {}", senderRole, receiverRole);

        // Règles métier pour transfert universel:
        // - Client → Client uniquement
        // - Agent → Agent uniquement
        // - Marchand → Marchand uniquement
        if (!senderRole.equals(receiverRole)) {
            throw new InvalidTransactionException(
                    String.format("Les %s ne peuvent transférer qu'à d'autres %s. Receiver: %s",
                            getRoleDisplayName(senderRole), getRoleDisplayName(senderRole), getRoleDisplayName(receiverRole))
            );
        }

        log.info("✅ Validation rôles transfert réussie: {} → {}", senderRole, receiverRole);
    }

    /**
     * Retourne le nom d'affichage du rôle
     */
    private String getRoleDisplayName(String role) {
        return switch (role) {
            case "client" -> "clients";
            case "agent" -> "agents";
            case "marchand" -> "marchands";
            default -> role + "s";
        };
    }

    /**
     * VALIDATION COMPLÈTE DU SOLDE ET DU PIN - CORRIGÉE
     */
    private void validateBalanceAndPIN(Long senderId, BigDecimal totalDebit, String pin, String receiverRole) {
        // Validation PIN
        validatePIN(senderId, pin);

        // Récupération du solde actuel
        BigDecimal currentBalance = walletService.getMyBalance(senderId);

        log.debug("🔍 Validation solde: SoldeActuel={}, TotalDébitRequis={}",
                currentBalance, totalDebit);

        if (currentBalance.compareTo(totalDebit) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Solde insuffisant. Solde actuel: %s BIF, Total requis: %s BIF",
                            currentBalance, totalDebit)
            );
        }
    }

    /**
     * EXÉCUTION ATOMIQUE DU TRANSFERT - CORRIGÉE POUR COMPORTEMENT COHÉRENT
     */
    private void executeAtomicTransfer(Long senderId, Long receiverId, BigDecimal amount,
                                       BigDecimal totalDebit) {
        try {
            log.info("💳 Début exécution atomique - Sender: {}, Receiver: {}, Amount: {}, TotalDebit: {}",
                    senderId, receiverId, amount, totalDebit);

            // Vérification solde sender AVANT débit
            BigDecimal senderBalanceBefore = walletRepository.findBalanceByUserId(senderId);
            BigDecimal receiverBalanceBefore = walletRepository.findBalanceByUserId(receiverId);

            log.info("📊 Soldes avant transfert - Sender: {} BIF, Receiver: {} BIF",
                    senderBalanceBefore, receiverBalanceBefore);

            if (senderBalanceBefore == null || senderBalanceBefore.compareTo(totalDebit) < 0) {
                throw new InsufficientBalanceException(
                        String.format("Solde insuffisant au moment de l'exécution. Solde: %s, Requis: %s",
                                senderBalanceBefore, totalDebit)
                );
            }

            // DÉBIT DU SENDER (montant + frais)
            BigDecimal frais = totalDebit.subtract(amount);
            log.info("➖ Tentative de débit pour sender {}: {} BIF (montant: {} BIF + frais: {} BIF)",
                    senderId, totalDebit, amount, frais);

            Wallet senderWallet = walletRepository.findByIdUser(senderId)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet sender non trouvé: " + senderId));

            BigDecimal newSenderBalance = senderWallet.getSolde().subtract(totalDebit);
            if (newSenderBalance.compareTo(BigDecimal.ZERO) < 0) {
                throw new InsufficientBalanceException("Solde insuffisant après calcul");
            }

            senderWallet.setSolde(newSenderBalance);
            senderWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(senderWallet);

            log.info("✅ Sender {} débité de {} BIF. Nouveau solde: {} BIF",
                    senderId, totalDebit, newSenderBalance);

            // CRÉDIT DU RECEIVER (montant COMPLET)
            log.info("➕ Tentative de crédit pour receiver {}: {} BIF (montant complet)", receiverId, amount);

            Wallet receiverWallet = walletRepository.findByIdUser(receiverId)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet receiver non trouvé: " + receiverId));

            BigDecimal newReceiverBalance = receiverWallet.getSolde().add(amount);
            receiverWallet.setSolde(newReceiverBalance);
            receiverWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(receiverWallet);

            log.info("✅ Receiver {} crédité de {} BIF. Nouveau solde: {} BIF",
                    receiverId, amount, newReceiverBalance);

            // Vérification finale des soldes
            BigDecimal senderBalanceAfter = walletRepository.findBalanceByUserId(senderId);
            BigDecimal receiverBalanceAfter = walletRepository.findBalanceByUserId(receiverId);

            log.info("📊 Soldes après transfert - Sender: {} BIF, Receiver: {} BIF",
                    senderBalanceAfter, receiverBalanceAfter);

            // Log détaillé pour le débogage
            log.info("📋 Détail transaction: Montant envoyé={}, Frais={}, Total débité={}, Montant reçu={}",
                    amount, frais, totalDebit, amount);

        } catch (Exception e) {
            log.error("❌ Erreur lors de l'exécution atomique du transfert: {}", e.getMessage());
            throw new RuntimeException("Échec de l'exécution du transfert: " + e.getMessage(), e);
        }
    }

    /**
     * MISE À JOUR DES COMMISSIONS DANS LA TRANSACTION
     */
    private void updateTransactionCommissions(Transaction transaction, BigDecimal agentCommission, BigDecimal platformShare) {
        transaction.setCommissionAgent(agentCommission);
        transaction.setPartPlateforme(platformShare);
        transactionRepository.save(transaction);
        log.info("💰 Commissions mises à jour - Agent: {} BIF, Plateforme: {} BIF",
                agentCommission, platformShare);
    }

    // DÉPÔT (CASH-IN) - Agent → Client/Marchand - CORRIGÉ
    @Transactional
    public TransactionResponse processDeposit(UniversalTransferRequest request, Long agentId) {
        Transaction transaction = null;

        try {
            log.info("💰 Dépôt Cash-In initié par agent: {} - Montant: {} - Receiver: {}",
                    agentId, request.amount(), request.receiverCode());

            // 1. ✅ VALIDATION DU PIN DE L'AGENT
            validatePIN(agentId, request.pin());

            // 2. VALIDATION DU RÔLE AGENT
            String senderRole = getCurrentUserRole();
            if (!"agent".equals(senderRole)) {
                throw new InvalidTransactionException("Seuls les agents peuvent effectuer des dépôts. Rôle actuel: " + senderRole);
            }

            // 3. VALIDER LE RECEIVER (doit être un client ou marchand)
            UserProfileResponse receiver = findUserByCode(request.receiverCode());
            if (receiver == null) {
                throw new ReceiverNotFoundException("Receiver non trouvé: " + request.receiverCode());
            }
            if (!"client".equals(receiver.role()) && !"marchand".equals(receiver.role())) {
                throw new InvalidTransactionException("Le receiver doit être un client ou marchand pour un dépôt. Rôle: " + receiver.role());
            }

            // 4. CALCUL DES FRAIS DEPUIS LA BASE DE DONNÉES
            BigDecimal fees = calculateFees(TYPE_CASH_IN, request.amount());
            BigDecimal netAmount = request.amount().subtract(fees);

            // 5. VALIDATION DU SOLDE AGENT
            BigDecimal agentBalance = walletRepository.findBalanceByUserId(agentId);
            if (agentBalance == null || agentBalance.compareTo(request.amount()) < 0) {
                throw new InsufficientBalanceException(
                        String.format("Solde agent insuffisant. Solde: %s BIF, Montant requis: %s BIF",
                                agentBalance, request.amount())
                );
            }

            // 6. CALCUL DES COMMISSIONS
            BigDecimal agentCommission = calculateAgentCommission(fees, TYPE_CASH_IN);
            BigDecimal platformShare = calculatePlatformShare(fees, agentCommission);

            // 7. CRÉATION TRANSACTION
            transaction = createTransaction(
                    agentId,
                    receiver.idUser(),
                    TYPE_CASH_IN,
                    request.amount(),
                    fees,
                    agentCommission,
                    platformShare,
                    agentId,
                    "Dépôt: " + request.description()
            );

            log.info("💳 Exécution débit/credit - Agent: {} → {}: {}, Montant: {}, Net: {}, Frais: {}",
                    agentId, receiver.role(), receiver.idUser(), request.amount(), netAmount, fees);

            // 8. EXÉCUTION DU TRANSFERT
            // L'agent débite le montant total, le receiver reçoit le net
            Wallet agentWallet = walletRepository.findByIdUser(agentId)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet agent non trouvé: " + agentId));

            BigDecimal newAgentBalance = agentWallet.getSolde().subtract(request.amount());
            agentWallet.setSolde(newAgentBalance);
            agentWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(agentWallet);

            Wallet receiverWallet = walletRepository.findByIdUser(receiver.idUser())
                    .orElseThrow(() -> new WalletNotFoundException("Wallet receiver non trouvé: " + receiver.idUser()));

            BigDecimal newReceiverBalance = receiverWallet.getSolde().add(netAmount);
            receiverWallet.setSolde(newReceiverBalance);
            receiverWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(receiverWallet);

            // 9. DISTRIBUTION DES COMMISSIONS
            distributeCommissions(transaction, agentCommission, platformShare);
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Dépôt Cash-In réussi - Transaction ID: {}", savedTransaction.getIdTransaction());

            return mapToTransactionResponse(savedTransaction, getPhone(agentId), receiver.phone(), getPhone(agentId));

        } catch (Exception e) {
            log.error("❌ Échec dépôt Cash-In: {}", e.getMessage());

            if (transaction != null) {
                try {
                    transaction.setStatus("failed");
                    transactionRepository.save(transaction);
                } catch (Exception ex) {
                    log.error("❌ Impossible de marquer la transaction comme failed: {}", ex.getMessage());
                }
            }

            throw e;
        } finally {
            monitoringAspect.recordTransactionVolume(request.amount().doubleValue());
        }
    }

    // RETRAIT (CASH-OUT) - Client/Marchand → Agent - CORRIGÉ
    @Transactional
    public TransactionResponse processWithdrawal(UniversalTransferRequest request, Long senderId) {
        Transaction transaction = null;

        try {
            log.info("💰 Retrait Cash-Out initié par {}: {} - Montant: {} - Receiver: {}",
                    getCurrentUserRole(), senderId, request.amount(), request.receiverCode());

            // 1. ✅ VALIDATION DU PIN
            validatePIN(senderId, request.pin());

            // 2. VALIDATION DU RÔLE SENDER (client ou marchand)
            String senderRole = getCurrentUserRole();
            if (!"client".equals(senderRole) && !"marchand".equals(senderRole)) {
                throw new InvalidTransactionException("Seuls les clients et marchands peuvent effectuer des retraits. Rôle actuel: " + senderRole);
            }

            UserProfileResponse agent = findUserByCode(request.receiverCode());
            if (agent == null) {
                throw new ReceiverNotFoundException("Agent non trouvé: " + request.receiverCode());
            }
            if (!"agent".equals(agent.role())) {
                throw new InvalidTransactionException("Le receiver doit être un agent pour un retrait. Rôle: " + agent.role());
            }

            // 3. DÉTERMINER LE TYPE DE TRANSACTION
            String transactionType = "client".equals(senderRole) ? TYPE_RETRAIT_CLIENT : TYPE_CASH_OUT;

            // 4. CALCUL DES FRAIS DEPUIS LA BASE DE DONNÉES
            BigDecimal fees = calculateFees(transactionType, request.amount());
            BigDecimal totalDebit = request.amount().add(fees);

            // Validation solde sender
            BigDecimal senderBalance = walletRepository.findBalanceByUserId(senderId);
            if (senderBalance == null || senderBalance.compareTo(totalDebit) < 0) {
                throw new InsufficientBalanceException(
                        String.format("Solde insuffisant. Solde: %s BIF, Montant requis: %s BIF",
                                senderBalance, totalDebit)
                );
            }

            // Calcul des commissions
            BigDecimal agentCommission = calculateAgentCommission(fees, transactionType);
            BigDecimal platformShare = calculatePlatformShare(fees, agentCommission);

            // Création transaction
            transaction = createTransaction(
                    senderId,
                    agent.idUser(),
                    transactionType,
                    request.amount(),
                    fees,
                    agentCommission,
                    platformShare,
                    agent.idUser(),
                    "Retrait: " + request.description()
            );

            log.info("💳 Exécution débit/credit - {}: {} → Agent: {}, Montant: {}, TotalDébit: {}, Frais: {}",
                    senderRole, senderId, agent.idUser(), request.amount(), totalDebit, fees);

            // Exécution du transfert
            Wallet senderWallet = walletRepository.findByIdUser(senderId)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet sender non trouvé: " + senderId));

            BigDecimal newSenderBalance = senderWallet.getSolde().subtract(totalDebit);
            senderWallet.setSolde(newSenderBalance);
            senderWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(senderWallet);

            Wallet agentWallet = walletRepository.findByIdUser(agent.idUser())
                    .orElseThrow(() -> new WalletNotFoundException("Wallet agent non trouvé: " + agent.idUser()));

            BigDecimal newAgentBalance = agentWallet.getSolde().add(request.amount());
            agentWallet.setSolde(newAgentBalance);
            agentWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(agentWallet);

            distributeCommissions(transaction, agentCommission, platformShare);
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Retrait {} réussi - Transaction ID: {}", transactionType, savedTransaction.getIdTransaction());

            return mapToTransactionResponse(savedTransaction, getPhone(senderId), agent.phone(), agent.phone());

        } catch (Exception e) {
            log.error("❌ Échec retrait: {}", e.getMessage());

            if (transaction != null) {
                try {
                    transaction.setStatus("failed");
                    transactionRepository.save(transaction);
                } catch (Exception ex) {
                    log.error("❌ Impossible de marquer la transaction comme failed: {}", ex.getMessage());
                }
            }

            throw e;
        } finally {
            monitoringAspect.recordTransactionVolume(request.amount().doubleValue());
        }
    }

    /**
     * DÉTERMINE LE TYPE DE TRANSACTION SELON LES RÔLES - NOUVELLE LOGIQUE
     */
    private String determineTransactionType(String senderRole, String receiverRole) {
        // CASH-IN: Agent → Client/Marchand
        if ("agent".equals(senderRole) && ("client".equals(receiverRole) || "marchand".equals(receiverRole))) {
            return TYPE_CASH_IN;
        }
        // CASH-OUT/RETRAIT: Client/Marchand → Agent
        else if (("client".equals(senderRole) || "marchand".equals(senderRole)) && "agent".equals(receiverRole)) {
            return "client".equals(senderRole) ? TYPE_RETRAIT_CLIENT : TYPE_CASH_OUT;
        }
        // PAIEMENT: Client → Marchand
        else if ("client".equals(senderRole) && "marchand".equals(receiverRole)) {
            return TYPE_PAIEMENT_MARCHAND;
        }
        // TRANSFERTS entre mêmes rôles
        else if ("client".equals(senderRole) && "client".equals(receiverRole)) {
            return TYPE_TRANSFERT_CLIENT;
        }
        else if ("agent".equals(senderRole) && "agent".equals(receiverRole)) {
            return TYPE_TRANSFERT_AGENT;
        }
        else if ("marchand".equals(senderRole) && "marchand".equals(receiverRole)) {
            return TYPE_TRANSFERT_MARCHAND;
        }
        else {
            throw new InvalidTransactionException(
                    String.format("Combinaison de rôles non supportée: %s → %s", senderRole, receiverRole)
            );
        }
    }

    /**
     * CALCUL DES FRAIS - GÈRE LES DIFFÉRENTS TYPES
     */
    private BigDecimal calculateFees(String transactionType, BigDecimal amount) {
        // retrait_client utilise la même logique que cash_out
        String feeType = TYPE_RETRAIT_CLIENT.equals(transactionType) ? TYPE_CASH_OUT : transactionType;
        return feeCalculationService.calculateFeesFromDatabase(feeType, amount);
    }

    /**
     * CALCUL DES COMMISSIONS AGENT - NOUVELLE LOGIQUE
     */
    private BigDecimal calculateAgentCommission(BigDecimal fees, String transactionType) {
        // Pour les transferts et paiements, 100% pour la plateforme → 0% pour l'agent
        if (TYPE_TRANSFERT_CLIENT.equals(transactionType) ||
                TYPE_TRANSFERT_AGENT.equals(transactionType) ||
                TYPE_TRANSFERT_MARCHAND.equals(transactionType) ||
                TYPE_PAIEMENT_MARCHAND.equals(transactionType)) {
            return BigDecimal.ZERO;
        }

        // Pour cash_in, cash_out et retrait_client, 30% pour l'agent
        if (TYPE_CASH_IN.equals(transactionType) ||
                TYPE_CASH_OUT.equals(transactionType) ||
                TYPE_RETRAIT_CLIENT.equals(transactionType)) {
            return fees.multiply(new BigDecimal("0.30")); // 30% pour l'agent
        }

        return BigDecimal.ZERO;
    }

    /**
     * CALCUL PART PLATEFORME
     */
    private BigDecimal calculatePlatformShare(BigDecimal fees, BigDecimal agentCommission) {
        return fees.subtract(agentCommission);
    }

    // MÉTHODES PRIVÉES EXISTANTES (conservées)
    private UserProfileResponse findUserByCode(String userCode) {
        try {
            log.debug("🔍 Recherche utilisateur par code: {}", userCode);

            UserType userType = determineUserType(userCode);

            switch (userType) {
                case CLIENT:
                    return findClientByCode(userCode);
                case AGENT:
                    return findAgentByCode(userCode);
                case MARCHAND:
                    return findMarchandByCode(userCode);
                default:
                    throw new ReceiverNotFoundException("Type d'utilisateur non supporté: " + userCode);
            }

        } catch (Exception e) {
            log.error("❌ Erreur recherche utilisateur {}: {}", userCode, e.getMessage());
            throw new ReceiverNotFoundException("Erreur lors de la recherche du receiver: " + userCode);
        }
    }

    private UserType determineUserType(String userCode) {
        if (userCode == null || userCode.length() < 2) {
            throw new ReceiverNotFoundException("Code utilisateur invalide: " + userCode);
        }

        char prefix = userCode.toUpperCase().charAt(0);
        return switch (prefix) {
            case 'C' -> UserType.CLIENT;
            case 'A' -> UserType.AGENT;
            case 'M' -> UserType.MARCHAND;
            default -> throw new ReceiverNotFoundException("Préfixe utilisateur invalide: " + prefix);
        };
    }

    private UserProfileResponse findClientByCode(String clientCode) {
        try {
            log.info("🔍 WALLET SERVICE - Appel UserService pour client: {}", clientCode);

            long startTime = System.currentTimeMillis();
            ResponseEntity<RoleInfoResponse> response = userServiceClient.getRoleInfoByCode("client", clientCode);
            long duration = System.currentTimeMillis() - startTime;

            log.info("🔍 WALLET SERVICE - Réponse reçue en {}ms", duration);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                RoleInfoResponse roleInfo = response.getBody();

                log.info("📥 WALLET SERVICE - DONNÉES REÇUES:");
                log.info("📥 - ID: {}", roleInfo.idUser());
                log.info("📥 - Username: {}", roleInfo.username());
                log.info("📥 - Role: {}", roleInfo.role());
                log.info("📥 - Phone: {}", roleInfo.phone());
                log.info("📥 - Active: {}", roleInfo.isActive());

                if (!"client".equals(roleInfo.role())) {
                    log.error("❌ WALLET SERVICE - Mauvais rôle: {} au lieu de 'client'", roleInfo.role());
                    throw new InvalidTransactionException("Le code correspond à un " + roleInfo.role() + ", pas un client");
                }

                UserProfileResponse client = convertToUserProfileResponse(roleInfo);
                log.info("✅ WALLET SERVICE - Client validé: {} ({})", client.username(), client.idUser());
                return client;
            } else {
                log.error("❌ WALLET SERVICE - Réponse non 2xx ou body null. Status: {}, Body null: {}",
                        response.getStatusCode(), response.getBody() == null);
                throw new ReceiverNotFoundException("Client non trouvé avec le code: " + clientCode);
            }

        } catch (Exception e) {
            log.error("❌ WALLET SERVICE - Erreur appel UserService: {} - {}",
                    e.getClass().getSimpleName(), e.getMessage());
            throw new ReceiverNotFoundException("Client non trouvé: " + clientCode);
        }
    }

    private UserProfileResponse findAgentByCode(String agentCode) {
        try {
            ResponseEntity<RoleInfoResponse> response = userServiceClient.getRoleInfoByCode("agent", agentCode);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                RoleInfoResponse roleInfo = response.getBody();
                if (!"agent".equals(roleInfo.role())) {
                    throw new InvalidTransactionException("Le code correspond à un " + roleInfo.role() + ", pas un agent");
                }
                return convertToUserProfileResponse(roleInfo);
            }

            throw new ReceiverNotFoundException("Agent non trouvé avec le code: " + agentCode);

        } catch (Exception e) {
            log.error("❌ Erreur recherche agent {}: {}", agentCode, e.getMessage());
            throw new ReceiverNotFoundException("Agent non trouvé: " + agentCode);
        }
    }

    private UserProfileResponse findMarchandByCode(String marchandCode) {
        try {
            ResponseEntity<RoleInfoResponse> response = userServiceClient.getRoleInfoByCode("marchand", marchandCode);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                RoleInfoResponse roleInfo = response.getBody();
                if (!"marchand".equals(roleInfo.role())) {
                    throw new InvalidTransactionException("Le code correspond à un " + roleInfo.role() + ", pas un marchand");
                }
                return convertToUserProfileResponse(roleInfo);
            }

            throw new ReceiverNotFoundException("Marchand non trouvé avec le code: " + marchandCode);

        } catch (Exception e) {
            log.error("❌ Erreur recherche marchand {}: {}", marchandCode, e.getMessage());
            throw new ReceiverNotFoundException("Marchand non trouvé: " + marchandCode);
        }
    }

    private UserProfileResponse convertToUserProfileResponse(RoleInfoResponse roleInfo) {
        return new UserProfileResponse(
                roleInfo.idUser(),
                roleInfo.phone(),
                roleInfo.username(),
                null,
                roleInfo.role(),
                roleInfo.isActive(),
                null,
                null,
                null, null, null, null, null
        );
    }

    /**
     * CRÉATION DE LA TRANSACTION AVEC STATUT INITIAL
     */
    private Transaction createTransaction(Long senderId, Long receiverId, String type,
                                          BigDecimal amount, BigDecimal fees,
                                          BigDecimal commissionAgent, BigDecimal partPlateforme,
                                          Long agentId, String description) {
        Transaction transaction = new Transaction();
        transaction.setIdSender(senderId);
        transaction.setIdReceiver(receiverId);
        transaction.setType(type);
        transaction.setMontant(amount);
        transaction.setFrais(fees);
        transaction.setCommissionAgent(commissionAgent);
        transaction.setPartPlateforme(partPlateforme);
        transaction.setIdAgentImplique(agentId);
        transaction.setDescription(description);
        transaction.setStatus("pending"); // Statut initial
        transaction.setDate(LocalDateTime.now());

        Transaction savedTransaction = transactionRepository.save(transaction);
        log.info("📝 Transaction créée: ID {} - Type: {} - Statut: {}",
                savedTransaction.getIdTransaction(), type, "pending");

        return savedTransaction;
    }

    private Long getAgentIdIfApplicable(String senderRole, String receiverRole, Long senderId, Long receiverId) {
        if ("agent".equals(senderRole)) return senderId;
        if ("agent".equals(receiverRole)) return receiverId;
        return null;
    }

    private void distributeCommissions(Transaction transaction, BigDecimal agentCommission, BigDecimal platformShare) {
        Long agentId = getAgentIdIfApplicable(
                getCurrentUserRole(),
                getReceiverRole(transaction.getIdReceiver()),
                transaction.getIdSender(),
                transaction.getIdReceiver()
        );

        // Commission agent
        if (agentCommission.compareTo(BigDecimal.ZERO) > 0 && agentId != null) {
            AgentCommission commission = new AgentCommission();
            commission.setIdTransaction(transaction.getIdTransaction());
            commission.setIdAgent(agentId);
            commission.setMontant(agentCommission);
            commission.setDateAttribution(LocalDateTime.now());
            commission.setStatus("pending");
            agentCommissionRepository.save(commission);
            log.info("💰 Commission distribuée: {} BIF à agent {}", agentCommission, agentId);
        }

        // Revenus plateforme
        if (platformShare.compareTo(BigDecimal.ZERO) > 0) {
            PlatformEarnings earnings = new PlatformEarnings();
            earnings.setIdTransaction(transaction.getIdTransaction());
            earnings.setTypeEarning("frais_transaction");
            earnings.setMontantEarning(platformShare);
            earnings.setDescription("Revenus de transaction " + transaction.getType());
            earnings.setStatut("credited");
            platformEarningsRepository.save(earnings);
            log.info("🏢 Revenus plateforme: {} BIF", platformShare);
        }
    }

    private String getCurrentUserRole() {
        try {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof org.springframework.security.core.userdetails.UserDetails) {
                var userDetails = (org.springframework.security.core.userdetails.UserDetails) authentication.getPrincipal();
                return userDetails.getAuthorities().stream()
                        .findFirst()
                        .map(auth -> auth.getAuthority().replace("ROLE_", "").toLowerCase())
                        .orElse("client");
            }
        } catch (Exception e) {
            log.warn("⚠️ Impossible de récupérer le rôle, utilisation par défaut: client");
        }
        return "client";
    }

    private String getReceiverRole(Long receiverId) {
        try {
            if (receiverId == null) return null;
            // Utiliser l'endpoint public avec gestion d'erreur améliorée
            ResponseEntity<UserProfileResponse> response = userServiceClient.getUserByIdPublic(receiverId);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return response.getBody().role();
            }
            return null;
        } catch (Exception e) {
            log.warn("⚠️ Impossible de récupérer le rôle du receiver {}: {}", receiverId, e.getMessage());
            return null;
        }
    }

    /**
     * VALIDATION DU PIN
     */
    private void validatePIN(Long userId, String pin) {
        try {
            log.info("🔐 Validation PIN pour l'utilisateur: {}", userId);

            if (pin == null || pin.trim().isEmpty()) {
                throw new InvalidPINException("PIN non fourni");
            }

            Map<String, String> request = Map.of("pin", pin);
            ResponseEntity<Map<String, Object>> response = userServiceClient.validateUserPIN(userId, request);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> result = response.getBody();
                Boolean isValid = (Boolean) result.get("pin_valid");

                if (Boolean.TRUE.equals(isValid)) {
                    log.info("✅ PIN validé avec succès pour l'utilisateur: {}", userId);
                } else {
                    throw new InvalidPINException("PIN invalide");
                }
            } else {
                throw new InvalidPINException("Erreur lors de la validation du PIN");
            }

        } catch (Exception e) {
            log.error("❌ Erreur validation PIN pour l'utilisateur {}: {}", userId, e.getMessage());
            throw new InvalidPINException("Erreur lors de la validation du PIN");
        }
    }

    /**
     * MISE À JOUR DU TIMESTAMP DU WALLET
     */
    private void updateWalletTimestamp(Long userId) {
        try {
            walletRepository.findByIdUser(userId).ifPresent(wallet -> {
                wallet.setUpdatedAt(LocalDateTime.now());
                walletRepository.save(wallet);
            });
        } catch (Exception e) {
            log.warn("⚠️ Impossible de mettre à jour le timestamp du wallet {}: {}", userId, e.getMessage());
        }
    }

    /**
     * MAPPING POUR LA RÉPONSE - CORRIGÉ POUR MONTRER LE BON MONTANT NET
     */
    private TransactionResponse mapToTransactionResponse(Transaction transaction, String senderPhone,
                                                         String receiverPhone, String agentPhone) {
        // CORRECTION: Le montant net est ce que le receiver reçoit
        // Pour tous les transferts, le receiver reçoit le montant complet
        BigDecimal montantNet = transaction.getMontant();

        return new TransactionResponse(
                transaction.getIdTransaction(),
                transaction.getType(),
                transaction.getMontant(),
                transaction.getFrais(),
                montantNet,  // Receiver reçoit le montant complet
                senderPhone,
                receiverPhone,
                agentPhone,
                transaction.getStatus(),
                transaction.getDate(),
                transaction.getDescription()
        );
    }

    private String getPhone(Long userId) {
        try {
            if (userId == null) return null;
            // Utiliser l'endpoint public avec gestion d'erreur
            ResponseEntity<UserProfileResponse> response = userServiceClient.getUserByIdPublic(userId);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return response.getBody().phone();
            }
            // Fallback si l'appel échoue
            return "+2577" + String.format("%07d", userId);
        } catch (Exception e) {
            log.warn("⚠️ Impossible de récupérer le téléphone pour user {}, utilisation par défaut", userId);
            return "+2577" + String.format("%07d", userId);
        }
    }

    private String getAgentPhone(Long agentId) {
        return agentId != null ? getPhone(agentId) : null;
    }

    // ENUM pour les types d'utilisateurs
    private enum UserType {
        CLIENT, AGENT, MARCHAND
    }

    // EXCEPTIONS MÉTIER
    public static class ReceiverNotFoundException extends RuntimeException {
        public ReceiverNotFoundException(String message) { super(message); }
    }

    public static class InvalidTransactionException extends RuntimeException {
        public InvalidTransactionException(String message) { super(message); }
    }

    public static class InvalidPINException extends RuntimeException {
        public InvalidPINException(String message) { super(message); }
    }

    public static class InsufficientBalanceException extends RuntimeException {
        public InsufficientBalanceException(String message) { super(message); }
    }

    public static class InvalidAgentException extends RuntimeException {
        public InvalidAgentException(String message) { super(message); }
    }

    public static class WalletNotFoundException extends RuntimeException {
        public WalletNotFoundException(String message) { super(message); }
    }
}