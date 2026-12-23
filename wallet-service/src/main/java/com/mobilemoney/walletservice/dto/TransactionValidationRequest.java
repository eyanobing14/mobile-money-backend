package com.mobilemoney.walletservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

// Pour la validation des receivers
public record TransactionValidationRequest(
        @NotNull String receiverCode,
        @NotNull String transactionType,
        @NotNull @DecimalMin("100.00") BigDecimal amount
) {}

