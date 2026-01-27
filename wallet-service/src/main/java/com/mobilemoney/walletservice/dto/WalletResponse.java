// [file name]: WalletResponse.java
package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WalletResponse(
        Long idUser,
        BigDecimal solde,
        String currency,
        LocalDateTime updatedAt,
        LocalDateTime lastTransactionDate,
        Long totalTransactions
) {}