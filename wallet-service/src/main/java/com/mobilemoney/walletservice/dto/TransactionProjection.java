
package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface TransactionProjection {
    Long getIdTransaction();
    String getType();
    BigDecimal getMontant();
    BigDecimal getFrais();
    LocalDateTime getDate();
    String getStatus();
    Long getIdSender();
    Long getIdReceiver();

    default TransactionResponse toResponse() {
        return new TransactionResponse(
                getIdTransaction(),
                getType(),
                getMontant(),
                getFrais(),
                getMontant().subtract(getFrais()),
                null, // Serait rempli par une jointure
                null, // Serait rempli par une jointure  
                null, // Serait rempli par une jointure
                getStatus(),
                getDate(),
                null
        );
    }
}