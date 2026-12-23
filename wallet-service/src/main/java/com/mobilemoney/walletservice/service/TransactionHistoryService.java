package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.client.UserServiceClient;
import com.mobilemoney.walletservice.dto.PaginationInfo;
import com.mobilemoney.walletservice.dto.TransactionListResponse;
import com.mobilemoney.walletservice.dto.TransactionResponse;
import com.mobilemoney.walletservice.dto.UserProfileResponse;
import com.mobilemoney.walletservice.entity.Transaction;
import com.mobilemoney.walletservice.repository.TransactionRepository;
import com.mobilemoney.walletservice.specification.TransactionSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TransactionHistoryService {

    private final TransactionRepository transactionRepository;
    private final UserServiceClient userServiceClient;

    public TransactionListResponse getUserTransactions(Long userId, String type, String status,
                                                       LocalDateTime startDate, LocalDateTime endDate,
                                                       BigDecimal minAmount, BigDecimal maxAmount,
                                                       Pageable pageable) {

        return getUserTransactions(userId, type, status, startDate, endDate, minAmount, maxAmount, pageable, false);
    }

    public TransactionListResponse getAllTransactions(String type, String status,
                                                      LocalDateTime startDate, LocalDateTime endDate,
                                                      BigDecimal minAmount, BigDecimal maxAmount,
                                                      Pageable pageable) {

        return getUserTransactions(null, type, status, startDate, endDate, minAmount, maxAmount, pageable, true);
    }

    private TransactionListResponse getUserTransactions(Long userId, String type, String status,
                                                        LocalDateTime startDate, LocalDateTime endDate,
                                                        BigDecimal minAmount, BigDecimal maxAmount,
                                                        Pageable pageable, boolean isAdminRequest) {

        // Construction de la specification avec tous les filtres
        Specification<Transaction> spec = Specification.where(null);
        
        // N'appliquer le filtre userId que si ce n'est pas une requête admin
        if (!isAdminRequest && userId != null) {
            spec = spec.and(TransactionSpecifications.hasUserId(userId));
        }
        
        spec = spec.and(TransactionSpecifications.hasType(type))
                .and(TransactionSpecifications.hasStatus(status))
                .and(TransactionSpecifications.dateBetween(startDate, endDate))
                .and(TransactionSpecifications.amountBetween(minAmount, maxAmount));

        Page<Transaction> transactions = transactionRepository.findAll(spec, pageable);

        List<TransactionResponse> transactionResponses = transactions.getContent().stream()
                .map(this::mapToTransactionResponse)
                .toList();

        return new TransactionListResponse(
                transactionResponses,
                new PaginationInfo(
                        transactions.getNumber() + 1,
                        transactions.getSize(),
                        transactions.getTotalElements(),
                        transactions.getTotalPages()
                )
        );
    }

    public TransactionResponse getTransactionDetail(Long transactionId, Long userId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new TransactionNotFoundException("Transaction non trouvée"));

        // Vérifier que l'utilisateur est concerné par cette transaction
        if (!userId.equals(transaction.getIdSender()) && !userId.equals(transaction.getIdReceiver())) {
            throw new AccessDeniedException("Accès non autorisé à cette transaction");
        }

        return mapToTransactionResponse(transaction);
    }

    private TransactionResponse mapToTransactionResponse(Transaction transaction) {
        BigDecimal montantNet = transaction.getMontant().subtract(transaction.getFrais());

        // Récupérer les vrais numéros de téléphone depuis le service utilisateur
        String senderPhone = getPhoneFromUserService(transaction.getIdSender());
        String receiverPhone = getPhoneFromUserService(transaction.getIdReceiver());
        String agentPhone = getPhoneFromUserService(transaction.getIdAgentImplique());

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

    private String getPhoneFromUserService(Long userId) {
        if (userId == null) {
            return null;
        }

        try {
            // Appeler le service utilisateur pour récupérer le profil
            ResponseEntity<UserProfileResponse> response = userServiceClient.getUserByIdPublic(userId);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                UserProfileResponse userProfile = response.getBody();

                // Extraire le numéro de téléphone du UserProfileResponse
                // Le champ est "phone" selon le record UserProfileResponse
                String phone = userProfile.phone();

                if (phone != null && !phone.isEmpty()) {
                    return phone;
                }
            }
        } catch (Exception e) {
            // En cas d'erreur, retourner l'ID utilisateur comme fallback
            return "ID: " + userId;
        }

        // Fallback si pas de numéro trouvé
        return "ID: " + userId;
    }

    public static class TransactionNotFoundException extends RuntimeException {
        public TransactionNotFoundException(String message) { super(message); }
    }

    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }
}