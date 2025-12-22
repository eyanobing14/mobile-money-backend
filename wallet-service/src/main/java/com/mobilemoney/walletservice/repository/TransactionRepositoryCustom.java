package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface TransactionRepositoryCustom {
    Page<Transaction> findAllWithFilters(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount, Pageable pageable);

    long countAllWithFilters(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount);

    // Nouvelle méthode pour les exports
    List<Transaction> findAllWithFiltersForExport(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount);
}