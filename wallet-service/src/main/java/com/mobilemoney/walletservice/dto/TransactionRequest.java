package com.mobilemoney.walletservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record TransactionRequest(
        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "100.00", message = "Le montant minimum est 100.00")
        BigDecimal montant,

        String description,
        String clientPhone,
        String receiverPhone,
        String marchandCode,
        String clientPin,
        String preuve
) {}