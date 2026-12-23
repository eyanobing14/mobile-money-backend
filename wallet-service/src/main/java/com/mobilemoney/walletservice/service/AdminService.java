// [file name]: AdminService.java
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.AgentCommissionResponse;
import com.mobilemoney.walletservice.dto.TransactionListResponse;
import com.mobilemoney.walletservice.dto.TransactionResponse;
import com.mobilemoney.walletservice.entity.AgentCommission;
import com.mobilemoney.walletservice.entity.Transaction;
import com.mobilemoney.walletservice.repository.AgentCommissionRepository;
import com.mobilemoney.walletservice.repository.PlatformEarningsRepository;
import com.mobilemoney.walletservice.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final TransactionRepository transactionRepository;
    private final AgentCommissionRepository agentCommissionRepository;
    private final PlatformEarningsRepository platformEarningsRepository;

    public TransactionListResponse getAllTransactionsWithFilters(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount, Pageable pageable) {

        Page<Transaction> transactions = transactionRepository.findAllWithFilters(
                type, status, agentId, startDate, endDate, minAmount, maxAmount, pageable);

        List<TransactionResponse> transactionResponses = transactions.getContent().stream()
                .map(this::mapToTransactionResponse)
                .toList();

        return new TransactionListResponse(
                transactionResponses,
                new com.mobilemoney.walletservice.dto.PaginationInfo(
                        transactions.getNumber() + 1,
                        transactions.getSize(),
                        transactions.getTotalElements(),
                        transactions.getTotalPages()
                )
        );
    }

    public AgentCommissionResponse getAgentCommissions(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly, Pageable pageable) {

        // Vérifier que l'agent existe
        // (à implémenter avec appel user-service)

        Page<AgentCommission> commissions = agentCommissionRepository.findByAgentWithFilters(
                idAgent, startDate, endDate, paidOnly, pageable);

        BigDecimal totalEarned = agentCommissionRepository.getTotalEarnedCommissions(idAgent);
        BigDecimal totalPaid = agentCommissionRepository.getTotalPaidCommissions(idAgent);
        BigDecimal pending = agentCommissionRepository.getTotalPendingCommissions(idAgent);

        List<AgentCommissionResponse.CommissionDetail> commissionDetails = commissions.getContent().stream()
                .map(commission -> new AgentCommissionResponse.CommissionDetail(
                        commission.getIdCommission(),
                        commission.getIdTransaction(),
                        "transaction", // À récupérer depuis la transaction
                        commission.getMontant(),
                        commission.getDateAttribution().toLocalDate(),
                        commission.getStatus()
                ))
                .toList();

        return new AgentCommissionResponse(
                idAgent,
                "A" + idAgent, // À récupérer depuis user-service
                totalEarned,
                totalPaid,
                pending,
                new AgentCommissionResponse.CommissionPeriod(
                        startDate != null ? startDate.toLocalDate() : LocalDateTime.now().minusMonths(1).toLocalDate(),
                        endDate != null ? endDate.toLocalDate() : LocalDateTime.now().toLocalDate()
                ),
                commissionDetails
        );
    }

    public Map<String, Object> payAllPendingCommissions(Long idAgent) {
        agentCommissionRepository.markAllPendingAsPaid(idAgent);

        BigDecimal totalPaid = agentCommissionRepository.getTotalPendingCommissions(idAgent);

        return Map.of(
                "id_agent", idAgent,
                "total_paid", totalPaid,
                "message", "Toutes les commissions en attente ont été marquées comme payées"
        );
    }

    private TransactionResponse mapToTransactionResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getIdTransaction(),
                transaction.getType(),
                transaction.getMontant(),
                transaction.getFrais(),
                transaction.getMontant().subtract(transaction.getFrais()),
                getPhoneFromUserId(transaction.getIdSender()),
                getPhoneFromUserId(transaction.getIdReceiver()),
                getPhoneFromUserId(transaction.getIdAgentImplique()),
                transaction.getStatus(),
                transaction.getDate(),
                transaction.getDescription()
        );
    }
    public Map<String, Object> getDashboardStats(LocalDateTime startDate, LocalDateTime endDate) {
        Object[] stats = transactionRepository.getTransactionStats(startDate, endDate);
        return Map.of(
                "totalTransactions", stats[0],
                "totalVolume", stats[1],
                "totalFees", stats[2],
                "platformEarnings", platformEarningsRepository.getPlatformEarningsForPeriod(startDate, endDate)
        );
    }

    private String getPhoneFromUserId(Long userId) {
        // Implémentation simplifiée - en prod, appeler user-service
        return userId != null ? "+2577" + String.format("%07d", userId) : null;
    }

    // Exception métier
    public static class AgentNotFoundException extends RuntimeException {
        public AgentNotFoundException(String message) { super(message); }
    }
}