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
import org.springframework.transaction.annotation.Transactional;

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

        // Nettoyage des paramètres
        String cleanType = cleanStringParameter(type);
        String cleanStatus = cleanStringParameter(status);
        Long cleanAgentId = cleanLongParameter(agentId);
        BigDecimal cleanMinAmount = cleanBigDecimalParameter(minAmount);
        BigDecimal cleanMaxAmount = cleanBigDecimalParameter(maxAmount);

        // Utilisation de la nouvelle méthode Criteria API
        Page<Transaction> transactions = transactionRepository.findAllWithFilters(
                cleanType, cleanStatus, cleanAgentId, startDate, endDate,
                cleanMinAmount, cleanMaxAmount, pageable);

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

    public List<TransactionResponse> getAllTransactionsForExport(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount) {

        // Nettoyage des paramètres
        String cleanType = cleanStringParameter(type);
        String cleanStatus = cleanStringParameter(status);
        Long cleanAgentId = cleanLongParameter(agentId);
        BigDecimal cleanMinAmount = cleanBigDecimalParameter(minAmount);
        BigDecimal cleanMaxAmount = cleanBigDecimalParameter(maxAmount);

        // Utiliser la méthode pour export (sans pagination)
        List<Transaction> transactions = transactionRepository.findAllWithFiltersForExport(
                cleanType, cleanStatus, cleanAgentId, startDate, endDate,
                cleanMinAmount, cleanMaxAmount);

        return transactions.stream()
                .map(this::mapToTransactionResponse)
                .toList();
    }

    public AgentCommissionResponse getAgentCommissions(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly, Pageable pageable) {

        // Vérifier que l'agent existe
        if (!agentExists(idAgent)) {
            throw new AgentNotFoundException("Agent non trouvé avec l'ID: " + idAgent);
        }

        Page<AgentCommission> commissions = agentCommissionRepository.findByAgentWithFilters(
                idAgent, startDate, endDate, paidOnly, pageable);

        BigDecimal totalEarned = agentCommissionRepository.getTotalEarnedCommissions(idAgent);
        BigDecimal totalPaid = agentCommissionRepository.getTotalPaidCommissions(idAgent);
        BigDecimal pending = agentCommissionRepository.getTotalPendingCommissions(idAgent);

        List<AgentCommissionResponse.CommissionDetail> commissionDetails = commissions.getContent().stream()
                .map(commission -> new AgentCommissionResponse.CommissionDetail(
                        commission.getIdCommission(),
                        commission.getIdTransaction(),
                        getTransactionType(commission.getIdTransaction()), // Récupérer le type de transaction
                        commission.getMontant(),
                        commission.getDateAttribution().toLocalDate(),
                        commission.getStatus()
                ))
                .toList();

        return new AgentCommissionResponse(
                idAgent,
                getAgentName(idAgent), // À récupérer depuis user-service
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

    public List<AgentCommissionResponse.CommissionDetail> getAgentCommissionsForExport(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly) {

        // Vérifier que l'agent existe
        if (!agentExists(idAgent)) {
            throw new AgentNotFoundException("Agent non trouvé avec l'ID: " + idAgent);
        }

        // Utiliser la méthode pour export (sans pagination)
        List<AgentCommission> commissions = agentCommissionRepository.findByAgentWithFiltersForExport(
                idAgent, startDate, endDate, paidOnly);

        return commissions.stream()
                .map(commission -> new AgentCommissionResponse.CommissionDetail(
                        commission.getIdCommission(),
                        commission.getIdTransaction(),
                        getTransactionType(commission.getIdTransaction()),
                        commission.getMontant(),
                        commission.getDateAttribution().toLocalDate(),
                        commission.getStatus()
                ))
                .toList();
    }

    @Transactional
    public Map<String, Object> payAllPendingCommissions(Long idAgent) {
        // Vérifier que l'agent existe
        if (!agentExists(idAgent)) {
            throw new AgentNotFoundException("Agent non trouvé avec l'ID: " + idAgent);
        }

        int updatedCount = agentCommissionRepository.markAllPendingAsPaid(idAgent);

        BigDecimal totalPaid = agentCommissionRepository.getTotalPendingCommissions(idAgent);

        return Map.of(
                "id_agent", idAgent,
                "updated_count", updatedCount,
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

        // S'assurer que les résultats ne sont pas null
        Long totalTransactions = (stats != null && stats[0] != null) ? ((Number) stats[0]).longValue() : 0L;
        BigDecimal totalVolume = (stats != null && stats[1] != null) ? (BigDecimal) stats[1] : BigDecimal.ZERO;
        BigDecimal totalFees = (stats != null && stats[2] != null) ? (BigDecimal) stats[2] : BigDecimal.ZERO;

        BigDecimal platformEarnings = platformEarningsRepository.getPlatformEarningsForPeriod(startDate, endDate);

        return Map.of(
                "totalTransactions", totalTransactions,
                "totalVolume", totalVolume,
                "totalFees", totalFees,
                "platformEarnings", platformEarnings,
                "period", Map.of(
                        "startDate", startDate.toLocalDate().toString(),
                        "endDate", endDate.toLocalDate().toString()
                )
        );
    }

    private String getPhoneFromUserId(Long userId) {
        // Implémentation simplifiée - en prod, appeler user-service
        return userId != null ? "+2577" + String.format("%07d", userId) : null;
    }

    private String getAgentName(Long agentId) {
        // Implémentation simplifiée - en prod, appeler user-service
        return "Agent " + agentId;
    }

    private boolean agentExists(Long agentId) {
        // Implémentation simplifiée - en prod, vérifier avec user-service
        // Pour l'instant, on considère que l'agent existe si on a des commissions pour lui
        return agentCommissionRepository.getTotalEarnedCommissions(agentId).compareTo(BigDecimal.ZERO) > 0
                || agentCommissionRepository.findByIdAgent(agentId, Pageable.unpaged()).hasContent();
    }

    private String getTransactionType(Long transactionId) {
        // Implémentation simplifiée - en prod, récupérer depuis la transaction
        return transactionRepository.findById(transactionId)
                .map(Transaction::getType)
                .orElse("INCONNU");
    }

    // Méthodes utilitaires pour nettoyer les paramètres
    private String cleanStringParameter(String value) {
        if (value == null || value.trim().isEmpty() || "null".equalsIgnoreCase(value)) {
            return null;
        }
        return value.trim();
    }

    private Long cleanLongParameter(Long value) {
        if (value == null || value <= 0) {
            return null;
        }
        return value;
    }

    private BigDecimal cleanBigDecimalParameter(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return value;
    }

    // Exceptions métier
    public static class AgentNotFoundException extends RuntimeException {
        public AgentNotFoundException(String message) { super(message); }
    }

    public static class TransactionNotFoundException extends RuntimeException {
        public TransactionNotFoundException(String message) { super(message); }
    }
}