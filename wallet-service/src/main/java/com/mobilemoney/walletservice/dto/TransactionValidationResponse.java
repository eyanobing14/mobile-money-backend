package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;

public record TransactionValidationResponse(
        String receiverName,
        String receiverType,
        BigDecimal amount,
        BigDecimal fees,
        BigDecimal netAmount,
        BigDecimal totalDebit,  // Nouveau champ: ce que le sender paie au total
        String receiverPhone,
        String message
) {}