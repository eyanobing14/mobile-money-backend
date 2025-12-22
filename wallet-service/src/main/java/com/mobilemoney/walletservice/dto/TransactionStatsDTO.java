package com.mobilemoney.walletservice.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TransactionStatsDTO {
    private Long totalTransactions;
    private BigDecimal totalVolume;
    private BigDecimal totalFees;
}