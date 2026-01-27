package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionResponse(
        Long idTransaction,
        String type,
        BigDecimal montant,
        BigDecimal frais,
        BigDecimal montantNet,
        String senderPhone,
        String receiverPhone,
        String agentPhone,
        String status,
        LocalDateTime date,
        String description
) {}