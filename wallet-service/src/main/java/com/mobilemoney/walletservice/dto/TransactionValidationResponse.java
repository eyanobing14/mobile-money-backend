package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;

public record TransactionValidationResponse(
        String receiverName,
        String receiverType,
        BigDecimal amount,
        BigDecimal fees,
        BigDecimal netAmount,
        String receiverPhone,
        String message
) {}
