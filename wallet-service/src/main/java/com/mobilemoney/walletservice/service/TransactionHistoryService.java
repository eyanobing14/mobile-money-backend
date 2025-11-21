package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.PaginationInfo;
import com.mobilemoney.walletservice.dto.TransactionListResponse;
import com.mobilemoney.walletservice.dto.TransactionResponse;
import com.mobilemoney.walletservice.entity.Transaction;
import com.mobilemoney.walletservice.repository.TransactionRepository;
import com.mobilemoney.walletservice.specification.TransactionSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TransactionHistoryService {

    private final TransactionRepository transactionRepository;

    public TransactionListResponse getUserTransactions(Long userId, String type, String status,
                                                       LocalDateTime startDate, LocalDateTime endDate,
                                                       BigDecimal minAmount, BigDecimal maxAmount,
                                                       Pageable pageable) {

        // Construction de la specification avec tous les filtres
        Specification<Transaction> spec = Specification.where(TransactionSpecifications.hasUserId(userId))
                .and(TransactionSpecifications.hasType(type))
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

        return new TransactionResponse(
                transaction.getIdTransaction(),
                transaction.getType(),
                transaction.getMontant(),
                transaction.getFrais(),
                montantNet,
                getPhone(transaction.getIdSender()),
                getPhone(transaction.getIdReceiver()),
                getPhone(transaction.getIdAgentImplique()),
                transaction.getStatus(),
                transaction.getDate(),
                transaction.getDescription()
        );
    }

    private String getPhone(Long userId) {
        return userId != null ? "+2577" + String.format("%07d", userId) : null;
    }

    public static class TransactionNotFoundException extends RuntimeException {
        public TransactionNotFoundException(String message) { super(message); }
    }

    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }
}