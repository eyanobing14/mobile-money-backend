package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AgentCommissionResponse(
        Long idAgent,
        String codeAgent,
        BigDecimal totalEarned,
        BigDecimal totalPaid,
        BigDecimal pending,
        CommissionPeriod period,
        List<CommissionDetail> commissions
) {
    public record CommissionPeriod(LocalDate start, LocalDate end) {}

    public record CommissionDetail(
            Long idCommission,
            Long idTransaction,
            String type,
            BigDecimal montant,
            LocalDate date,
            String status
    ) {}
}