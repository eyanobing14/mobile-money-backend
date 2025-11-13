// [file name]: UniversalTransactionService.java - CORRIGÉ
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
        BigDecimal fees = feeCalculationService.calculateUniversalFees(
                getCurrentUserRole(),
                receiver.role(),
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

    // TRANSACTION UNIVERSELLE
    @Transactional
    public TransactionResponse processUniversalTransfer(UniversalTransferRequest request, Long senderId) {
        long startTime = System.currentTimeMillis();
        boolean success = false;

        try {
            log.info("🔄 Transfert universel: {} BIF de {} vers {}",
                    request.amount(), senderId, request.receiverCode());

            // Validation du receiver
            UserProfileResponse receiver = findUserByCode(request.receiverCode());
            validateTransaction(senderId, receiver.idUser(), request.amount(), request.pin());

            // Calcul des frais
            String senderRole = getCurrentUserRole();
            BigDecimal fees = feeCalculationService.calculateUniversalFees(senderRole, receiver.role(), request.amount());
            BigDecimal totalDebit = request.amount().add(fees);

            // Calcul des commissions
            BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, senderRole, receiver.role());
            BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

            // Création de la transaction
            Transaction transaction = createTransaction(
                    senderId,
                    receiver.idUser(),
                    "transfer",
                    request.amount(),
                    fees,
                    agentCommission,
                    platformShare,
                    getAgentIdIfApplicable(senderRole, receiver.role(), senderId, receiver.idUser()),
                    request.description()
            );

            // Exécution du transfert
            executeTransfer(senderId, receiver.idUser(), request.amount(), totalDebit);

            // Distribution des commissions si applicable
            distributeCommissions(transaction, agentCommission, platformShare);

            transaction.setStatus("completed");
            transactionRepository.save(transaction);

            log.info("✅ Transfert universel réussi: {} BIF de {} vers {}",
                    request.amount(), senderId, receiver.idUser());
            success = true;

            return mapToTransactionResponse(transaction, getPhone(senderId), receiver.phone(),
                    getAgentPhone(transaction.getIdAgentImplique()));

        } catch (Exception e) {
            log.error("❌ Transfert universel échoué: {}", e.getMessage());
            throw e;
        } finally {
            monitoringAspect.recordTransactionVolume(request.amount().doubleValue());
        }
    }

    // DÉPÔT (CASH-IN) - Agent → Client
    @Transactional
    public TransactionResponse processDeposit(UniversalTransferRequest request, Long agentId) {
        validateAgentRole(agentId);

        UserProfileResponse client = findUserByCode(request.receiverCode());
        if (!"client".equals(client.role())) {
            throw new InvalidTransactionException("Le receiver doit être un client pour un dépôt");
        }

        // Pour dépôt: agent envoie à client, frais payés par le client mais déduits du montant envoyé
        BigDecimal fees = feeCalculationService.calculateUniversalFees("agent", "client", request.amount());
        BigDecimal netAmount = request.amount().subtract(fees);

        // Calcul des commissions
        BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, "agent", "client");
        BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

        Transaction transaction = createTransaction(
                agentId,
                client.idUser(),
                "deposit",
                request.amount(),
                fees,
                agentCommission,
                platformShare,
                agentId,
                "Dépôt: " + request.description()
        );

        // L'agent débite le montant total, le client reçoit le net
        walletService.decrementBalance(agentId, request.amount());
        walletService.incrementBalance(client.idUser(), netAmount);

        distributeCommissions(transaction, agentCommission, platformShare);
        transaction.setStatus("completed");
        transactionRepository.save(transaction);

        return mapToTransactionResponse(transaction, getPhone(agentId), client.phone(), getPhone(agentId));
    }

    // RETRAIT (CASH-OUT) - Client → Agent
    @Transactional
    public TransactionResponse processWithdrawal(UniversalTransferRequest request, Long clientId) {
        UserProfileResponse agent = findUserByCode(request.receiverCode());
        if (!"agent".equals(agent.role())) {
            throw new InvalidTransactionException("Le receiver doit être un agent pour un retrait");
        }

        validatePIN(clientId, request.pin());

        BigDecimal fees = feeCalculationService.calculateUniversalFees("client", "agent", request.amount());
        BigDecimal totalDebit = request.amount().add(fees);

        // Calcul des commissions
        BigDecimal agentCommission = feeCalculationService.calculateAgentCommission(fees, "client", "agent");
        BigDecimal platformShare = feeCalculationService.calculatePlatformShare(fees, agentCommission);

        Transaction transaction = createTransaction(
                clientId,
                agent.idUser(),
                "withdrawal",
                request.amount(),
                fees,
                agentCommission,
                platformShare,
                agent.idUser(),
                "Retrait: " + request.description()
        );

        walletService.decrementBalance(clientId, totalDebit);
        walletService.incrementBalance(agent.idUser(), request.amount());

        distributeCommissions(transaction, agentCommission, platformShare);
        transaction.setStatus("completed");
        transactionRepository.save(transaction);

        return mapToTransactionResponse(transaction, getPhone(clientId), agent.phone(), agent.phone());
    }

    // NOUVELLE MÉTHODE : Récupération réelle depuis User Service
    private UserProfileResponse findUserByCode(String userCode) {
        try {
            log.debug("🔍 Recherche utilisateur par code: {}", userCode);

            // Déterminer le type d'utilisateur par le préfixe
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

            // ✅ LOG AVANT L'APPEL
            long startTime = System.currentTimeMillis();

            ResponseEntity<UserProfileResponse> response = userServiceClient.getClientByCode(clientCode);

            long duration = System.currentTimeMillis() - startTime;
            log.info("🔍 WALLET SERVICE - Réponse reçue en {}ms", duration);
            log.info("🔍 WALLET SERVICE - Status HTTP: {}", response.getStatusCode());
            log.info("🔍 WALLET SERVICE - Headers: {}", response.getHeaders());

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                UserProfileResponse client = response.getBody();

                // ✅ LOG CRITIQUE : Ce que Wallet Service reçoit vraiment
                log.info("📥 WALLET SERVICE - DONNÉES REÇUES:");
                log.info("📥 - ID: {}", client.idUser());
                log.info("📥 - Username: {}", client.username());
                log.info("📥 - Role: {}", client.role());
                log.info("📥 - Phone: {}", client.phone());
                log.info("📥 - Active: {}", client.isActive());

                // Vérification du rôle
                if (!"client".equals(client.role())) {
                    log.error("❌ WALLET SERVICE - Mauvais rôle: {} au lieu de 'client'", client.role());
                    throw new InvalidTransactionException("Le code correspond à un " + client.role() + ", pas un client");
                }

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
            // ✅ NE PAS RETIRER LE PRÉFIXE - utiliser le code complet "A00001"
            // Appel au User Service pour récupérer l'agent par son code COMPLET
            ResponseEntity<UserProfileResponse> response = userServiceClient.getAgentByCode(agentCode);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                UserProfileResponse agent = response.getBody();
                if (!"agent".equals(agent.role())) {
                    throw new InvalidTransactionException("Le code correspond à un " + agent.role() + ", pas un agent");
                }
                return agent;
            }

            throw new ReceiverNotFoundException("Agent non trouvé avec le code: " + agentCode);

        } catch (Exception e) {
            log.error("❌ Erreur recherche agent {}: {}", agentCode, e.getMessage());
            throw new ReceiverNotFoundException("Agent non trouvé: " + agentCode);
        }
    }

    private UserProfileResponse findMarchandByCode(String marchandCode) {
        try {
            // ✅ NE PAS RETIRER LE PRÉFIXE - utiliser le code complet "M12345"
            // Appel au User Service pour récupérer le marchand par son code COMPLET
            ResponseEntity<UserProfileResponse> response = userServiceClient.getMarchandByCode(marchandCode);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                UserProfileResponse marchand = response.getBody();
                if (!"marchand".equals(marchand.role())) {
                    throw new InvalidTransactionException("Le code correspond à un " + marchand.role() + ", pas un marchand");
                }
                return marchand;
            }

            throw new ReceiverNotFoundException("Marchand non trouvé avec le code: " + marchandCode);

        } catch (Exception e) {
            log.error("❌ Erreur recherche marchand {}: {}", marchandCode, e.getMessage());
            throw new ReceiverNotFoundException("Marchand non trouvé: " + marchandCode);
        }
    }

    // MÉTHODES PRIVÉES EXISTANTES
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
            log.debug("💰 Commission distribuée: {} BIF à agent {}", agentCommission, agentId);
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
            log.debug("🏢 Revenus plateforme: {} BIF", platformShare);
        }
    }

    private String getCurrentUserRole() {
        // Récupération du rôle depuis le contexte de sécurité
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
            UserProfileResponse receiver = userServiceClient.getUserById(receiverId).getBody();
            return receiver != null ? receiver.role() : null;
        } catch (Exception e) {
            log.warn("⚠️ Impossible de récupérer le rôle du receiver: {}", e.getMessage());
            return null;
        }
    }

    private void validateTransaction(Long senderId, Long receiverId, BigDecimal amount, String pin) {
        validatePIN(senderId, pin);

        // S'assurer que le wallet existe
        walletService.getOrCreateWallet(senderId);
        walletService.getOrCreateWallet(receiverId);

        BigDecimal balance = walletService.getMyBalance(senderId);
        if (balance.compareTo(amount) < 0) {
            throw new InsufficientBalanceException("Solde insuffisant. Solde actuel: " + balance + " BIF, Montant demandé: " + amount + " BIF");
        }
    }

    private void validatePIN(Long userId, String pin) {
        // Implémentation simplifiée - en prod, appeler Auth Service
        if (!"1234".equals(pin)) {
            throw new InvalidPINException("PIN invalide");
        }
    }

    private void validateAgentRole(Long agentId) {
        UserProfileResponse agent = findUserByCode("A" + agentId);
        if (!"agent".equals(agent.role())) {
            throw new InvalidAgentException("Utilisateur n'est pas un agent");
        }
    }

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
        transaction.setStatus("pending");
        transaction.setDate(LocalDateTime.now());
        return transactionRepository.save(transaction);
    }

    private void executeTransfer(Long senderId, Long receiverId, BigDecimal amount, BigDecimal totalDebit) {
        walletService.decrementBalance(senderId, totalDebit);
        walletService.incrementBalance(receiverId, amount);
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
            UserProfileResponse user = userServiceClient.getUserById(userId).getBody();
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
}