package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.AgentCommission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

public interface AgentCommissionRepositoryCustom {
    Page<AgentCommission> findByAgentWithFilters(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly, Pageable pageable);

    long countByAgentWithFilters(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly);

    // Nouvelle méthode pour les exports
    List<AgentCommission> findByAgentWithFiltersForExport(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly);
}