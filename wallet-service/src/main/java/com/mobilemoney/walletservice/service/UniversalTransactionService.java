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

    private String determineTransactionTypeForValidation(String senderRole, String receiverRole) {
        if ("client".equals(senderRole) && "marchand".equals(receiverRole)) {
            return "paiement_marchand";
        } else if ("agent".equals(senderRole) && "client".equals(receiverRole)) {
            return "cash_in";
        } else if ("client".equals(senderRole) && "agent".equals(receiverRole)) {
            return "cash_out";
        } else {
            return senderRole.toLowerCase() + "_to_" + receiverRole.toLowerCase();
        }
    }

    // VALIDATION DU RECEIVER - CORRIGÉE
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

        // Calculer les frais selon le type de transaction et les rôles
        BigDecimal fees = feeCalculationService.calculateFeesFromDatabase(
                determineTransactionTypeForValidation(getCurrentUserRole(), receiver.role()),
                request.amount()
        );

        BigDecimal netAmount = request.amount().subtract(fees);

        return new TransactionValidationResponse(
                receiver.username(), // receiverName
                receiver.role(),     // receiverType
                request.amount(),    // amount
                fees,               // fees
                netAmount,          // netAmount
                receiver.phone(),   // receiverPhone
                "Validation réussie" // message
        );
    }

    // TRANSACTION UNIVERSELLE - CORRIGÉE AVEC RESTRICTIONS DE RÔLE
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

            // 2. VALIDATION DES RÔLES - NOUVELLE VERSION
            validateRoleRestrictionsForTransfer(senderId, receiver);

            // 3. VALIDATION DU SOLDE AVANT TOUTE OPÉRATION
            validateBalanceAndPIN(senderId, request.amount(), request.pin(), receiver.role());

            // 4. CALCUL DES FRAIS
            String senderRole = getCurrentUserRole();
            BigDecimal fees = feeCalculationService.calculateFeesFromDatabase(
                    determineTransactionType(senderRole, receiver.role()),
                    request.amount()
            );

            BigDecimal totalDebit = request.amount().add(fees);

            log.info("💰 Calcul frais: Montant={}, Frais={}, TotalDébit={}",
                    request.amount(), fees, totalDebit);

            // 5. CRÉATION DE LA TRANSACTION (statut: pending)
            transaction = createTransaction(
                    senderId,
                    receiver.idUser(),
                    "transfert",
                    request.amount(),
                    fees,
                    BigDecimal.ZERO, // commission calculée après
                    BigDecimal.ZERO, // part plateforme calculée après
                    getAgentIdIfApplicable(senderRole, receiver.role(), senderId, receiver.idUser()),
                    request.description()
            );

            // 6. EXÉCUTION DU TRANSFERT (atomique)
            executeAtomicTransfer(senderId, receiver.idUser(), request.amount(), totalDebit);

            // 7. CALCUL ET DISTRIBUTION DES COMMISSIONS
            BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, senderRole, receiver.role());
            BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

            // Mise à jour de la transaction avec les commissions
            updateTransactionCommissions(transaction, agentCommission, platformShare);

            // Distribution des commissions
            distributeCommissions(transaction, agentCommission, platformShare);

            // 8. MISE À JOUR FINALE DU STATUT
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Transfert universel réussi: Transaction ID: {}, Montant: {} BIF",
                    savedTransaction.getIdTransaction(), request.amount());

            return mapToTransactionResponse(savedTransaction, getPhone(senderId), receiver.phone(),
                    getAgentPhone(savedTransaction.getIdAgentImplique()));

        } catch (Exception e) {
            log.error("❌ Échec transfert universel: {}", e.getMessage());

            // 9. GESTION D'ÉCHEC - Marquer la transaction comme failed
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
     * PAIEMENT MARCHAND - Client/Agent → Marchand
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
            if (!"client".equals(senderRole) && !"agent".equals(senderRole)) {
                throw new InvalidTransactionException("Seuls les clients et agents peuvent effectuer des paiements marchands. Sender: " + senderRole);
            }

            // 3. VALIDATION DU SOLDE ET PIN
            validateBalanceAndPIN(senderId, request.amount(), request.pin(), receiver.role());

            // 4. CALCUL DES FRAIS SPÉCIFIQUES PAIEMENT MARCHAND
            BigDecimal fees = feeCalculationService.calculateFeesFromDatabase("paiement_marchand", request.amount());
            BigDecimal totalDebit = request.amount().add(fees);

            log.info("💰 Calcul frais paiement: Montant={}, Frais={}, TotalDébit={}",
                    request.amount(), fees, totalDebit);

            // 5. CRÉATION DE LA TRANSACTION (type: paiement_marchand)
            transaction = createTransaction(
                    senderId,
                    receiver.idUser(),
                    "paiement_marchand", // Type spécifique pour paiement
                    request.amount(),
                    fees,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    getAgentIdIfApplicable(senderRole, receiver.role(), senderId, receiver.idUser()),
                    "Paiement: " + request.description()
            );

            // 6. EXÉCUTION DU TRANSFERT
            executeAtomicTransfer(senderId, receiver.idUser(), request.amount(), totalDebit);

            // 7. CALCUL ET DISTRIBUTION DES COMMISSIONS
            BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, senderRole, receiver.role());
            BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

            updateTransactionCommissions(transaction, agentCommission, platformShare);
            distributeCommissions(transaction, agentCommission, platformShare);

            // 8. MISE À JOUR FINALE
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
        switch (senderRole) {
            case "client":
                if (!"client".equals(receiverRole)) {
                    throw new InvalidTransactionException(
                            "Les clients ne peuvent transférer qu'à d'autres clients. Receiver: " + receiverRole
                    );
                }
                break;

            case "agent":
                if (!"agent".equals(receiverRole)) {
                    throw new InvalidTransactionException(
                            "Les agents ne peuvent transférer qu'à d'autres agents. Receiver: " + receiverRole
                    );
                }
                break;

            case "marchand":
                if (!"marchand".equals(receiverRole)) {
                    throw new InvalidTransactionException(
                            "Les marchands ne peuvent transférer qu'à d'autres marchands. Receiver: " + receiverRole
                    );
                }
                break;

            default:
                throw new InvalidTransactionException("Rôle sender non supporté: " + senderRole);
        }

        log.info("✅ Validation rôles transfert réussie: {} → {}", senderRole, receiverRole);
    }

    /**
     * VALIDATION COMPLÈTE DU SOLDE ET DU PIN
     */
    private void validateBalanceAndPIN(Long senderId, BigDecimal amount, String pin, String receiverRole) {
        // Validation PIN
        validatePIN(senderId, pin);

        // Récupération du solde actuel
        BigDecimal currentBalance = walletService.getMyBalance(senderId);

        // Calcul des frais pour la validation
        String senderRole = getCurrentUserRole();
        BigDecimal fees = feeCalculationService.calculateFeesFromDatabase(
                determineTransactionType(senderRole, receiverRole),
                amount
        );
        BigDecimal totalRequired = amount.add(fees);

        log.debug("🔍 Validation solde: SoldeActuel={}, Montant={}, Frais={}, TotalRequis={}",
                currentBalance, amount, fees, totalRequired);

        if (currentBalance.compareTo(totalRequired) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Solde insuffisant. Solde actuel: %s BIF, Montant requis: %s BIF (montant: %s BIF + frais: %s BIF)",
                            currentBalance, totalRequired, amount, fees)
            );
        }
    }

    /**
     * EXÉCUTION ATOMIQUE DU TRANSFERT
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

            // DÉBIT DU SENDER
            log.info("➖ Tentative de débit pour sender {}: {} BIF", senderId, totalDebit);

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

            // CRÉDIT DU RECEIVER
            log.info("➕ Tentative de crédit pour receiver {}: {} BIF", receiverId, amount);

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

    // DÉPÔT (CASH-IN) - Agent → Client - CORRIGÉ
    @Transactional
    public TransactionResponse processDeposit(UniversalTransferRequest request, Long agentId) {
        Transaction transaction = null;

        try {
            log.info("💰 Dépôt Cash-In initié par agent: {} - Montant: {} - Receiver: {}",
                    agentId, request.amount(), request.receiverCode());

            // 1. VALIDER QUE L'UTILISATEUR EST BIEN UN AGENT
            validateAgentRole(agentId);

            // 2. ✅ AJOUT: VALIDER LE PIN DE L'AGENT
            validatePIN(agentId, request.pin());

            // 3. VALIDER LE RECEIVER (doit être un client)
            UserProfileResponse client = findUserByCode(request.receiverCode());
            if (!"client".equals(client.role())) {
                throw new InvalidTransactionException("Le receiver doit être un client pour un dépôt");
            }

            // 4. CALCUL DES FRAIS
            BigDecimal fees = feeCalculationService.calculateFeesFromDatabase("cash_in", request.amount());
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
            BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, "agent", "client");
            BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

            // 7. CRÉATION TRANSACTION
            transaction = createTransaction(
                    agentId,
                    client.idUser(),
                    "cash_in",
                    request.amount(),
                    fees,
                    agentCommission,
                    platformShare,
                    agentId,
                    "Dépôt: " + request.description()
            );

            log.info("💳 Exécution débit/credit - Agent: {} → Client: {}, Montant: {}, Net: {}, Frais: {}",
                    agentId, client.idUser(), request.amount(), netAmount, fees);

            // 8. EXÉCUTION DU TRANSFERT
            // L'agent débite le montant total, le client reçoit le net
            Wallet agentWallet = walletRepository.findByIdUser(agentId)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet agent non trouvé: " + agentId));

            BigDecimal newAgentBalance = agentWallet.getSolde().subtract(request.amount());
            agentWallet.setSolde(newAgentBalance);
            agentWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(agentWallet);

            Wallet clientWallet = walletRepository.findByIdUser(client.idUser())
                    .orElseThrow(() -> new WalletNotFoundException("Wallet client non trouvé: " + client.idUser()));

            BigDecimal newClientBalance = clientWallet.getSolde().add(netAmount);
            clientWallet.setSolde(newClientBalance);
            clientWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(clientWallet);

            // 9. DISTRIBUTION DES COMMISSIONS
            distributeCommissions(transaction, agentCommission, platformShare);
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Dépôt Cash-In réussi - Transaction ID: {}", savedTransaction.getIdTransaction());

            return mapToTransactionResponse(savedTransaction, getPhone(agentId), client.phone(), getPhone(agentId));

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
        }
    }

    // RETRAIT (CASH-OUT) - Client → Agent - CORRIGÉ
    @Transactional
    public TransactionResponse processWithdrawal(UniversalTransferRequest request, Long clientId) {
        Transaction transaction = null;

        try {
            log.info("💰 Retrait Cash-Out initié par client: {} - Montant: {} - Receiver: {}",
                    clientId, request.amount(), request.receiverCode());

            UserProfileResponse agent = findUserByCode(request.receiverCode());
            if (!"agent".equals(agent.role())) {
                throw new InvalidTransactionException("Le receiver doit être un agent pour un retrait");
            }

            validatePIN(clientId, request.pin());

            BigDecimal fees = feeCalculationService.calculateFeesFromDatabase("cash_out", request.amount());
            BigDecimal totalDebit = request.amount().add(fees);

            // Validation solde client
            BigDecimal clientBalance = walletRepository.findBalanceByUserId(clientId);
            if (clientBalance == null || clientBalance.compareTo(totalDebit) < 0) {
                throw new InsufficientBalanceException(
                        String.format("Solde client insuffisant. Solde: %s BIF, Montant requis: %s BIF",
                                clientBalance, totalDebit)
                );
            }

            // Calcul des commissions
            BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, "client", "agent");
            BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

            // Création transaction
            transaction = createTransaction(
                    clientId,
                    agent.idUser(),
                    "cash_out",
                    request.amount(),
                    fees,
                    agentCommission,
                    platformShare,
                    agent.idUser(),
                    "Retrait: " + request.description()
            );

            log.info("💳 Exécution débit/credit - Client: {} → Agent: {}, Montant: {}, TotalDébit: {}, Frais: {}",
                    clientId, agent.idUser(), request.amount(), totalDebit, fees);

            // Exécution du transfert
            Wallet clientWallet = walletRepository.findByIdUser(clientId)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet client non trouvé: " + clientId));

            BigDecimal newClientBalance = clientWallet.getSolde().subtract(totalDebit);
            clientWallet.setSolde(newClientBalance);
            clientWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(clientWallet);

            Wallet agentWallet = walletRepository.findByIdUser(agent.idUser())
                    .orElseThrow(() -> new WalletNotFoundException("Wallet agent non trouvé: " + agent.idUser()));

            BigDecimal newAgentBalance = agentWallet.getSolde().add(request.amount());
            agentWallet.setSolde(newAgentBalance);
            agentWallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(agentWallet);

            distributeCommissions(transaction, agentCommission, platformShare);
            transaction.setStatus("completed");
            Transaction savedTransaction = transactionRepository.save(transaction);

            log.info("✅ Retrait Cash-Out réussi - Transaction ID: {}", savedTransaction.getIdTransaction());

            return mapToTransactionResponse(savedTransaction, getPhone(clientId), agent.phone(), agent.phone());

        } catch (Exception e) {
            log.error("❌ Échec retrait Cash-Out: {}", e.getMessage());

            if (transaction != null) {
                try {
                    transaction.setStatus("failed");
                    transactionRepository.save(transaction);
                } catch (Exception ex) {
                    log.error("❌ Impossible de marquer la transaction comme failed: {}", ex.getMessage());
                }
            }

            throw e;
        }
    }

    /**
     * NOUVELLE MÉTHODE: Détermine le type de transaction selon les rôles
     */
    private String determineTransactionType(String senderRole, String receiverRole) {
        // Mapping direct entre rôles et types de transaction
        if ("client".equals(senderRole) && "marchand".equals(receiverRole)) {
            return "paiement_marchand";
        } else if ("agent".equals(senderRole) && "client".equals(receiverRole)) {
            return "cash_in";
        } else if ("client".equals(senderRole) && "agent".equals(receiverRole)) {
            return "cash_out";
        } else {
            // Pour les autres cas, utiliser la clé universelle
            return senderRole.toLowerCase() + "_to_" + receiverRole.toLowerCase();
        }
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
            UserProfileResponse receiver = userServiceClient.getUserByIdPublic(receiverId).getBody();
            return receiver != null ? receiver.role() : null;
        } catch (Exception e) {
            log.warn("⚠️ Impossible de récupérer le rôle du receiver: {}", e.getMessage());
            return null;
        }
    }

    private void validatePIN(Long userId, String pin) {
        if (!"1234".equals(pin)) {
            throw new InvalidPINException("PIN invalide");
        }
    }

    private void validateAgentRole(Long agentId) {
        try {
            // Utiliser l'endpoint public
            ResponseEntity<UserProfileResponse> response = userServiceClient.getUserByIdPublic(agentId);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                UserProfileResponse agent = response.getBody();
                if (!"agent".equals(agent.role())) {
                    throw new InvalidAgentException("Utilisateur n'est pas un agent");
                }
                log.info("✅ Agent validé: {} ({})", agent.username(), agent.idUser());
            } else {
                throw new InvalidAgentException("Agent non trouvé avec l'ID: " + agentId);
            }
        } catch (Exception e) {
            log.error("❌ Erreur validation agent {}: {}", agentId, e.getMessage());
            throw new InvalidAgentException("Erreur lors de la validation de l'agent: " + agentId);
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

    private TransactionResponse mapToTransactionResponse(Transaction transaction, String senderPhone,
                                                         String receiverPhone, String agentPhone) {
        BigDecimal montantNet = transaction.getMontant().subtract(transaction.getFrais());

        return new TransactionResponse(
                transaction.getIdTransaction(),
                transaction.getType(),
                transaction.getMontant(),
                transaction.getFrais(),
                montantNet,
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
            // Utiliser l'endpoint public
            UserProfileResponse user = userServiceClient.getUserByIdPublic(userId).getBody();
            return user != null ? user.phone() : "+2577" + String.format("%07d", userId);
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