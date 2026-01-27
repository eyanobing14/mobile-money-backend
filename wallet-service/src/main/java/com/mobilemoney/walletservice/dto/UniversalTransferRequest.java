package com.mobilemoney.walletservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

// Pour les transferts universels
public record UniversalTransferRequest(
        @NotNull String receiverCode,
        @NotNull @DecimalMin("100.00") BigDecimal amount,
        @NotNull String pin,
        String description
) {}
