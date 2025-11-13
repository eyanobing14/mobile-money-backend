// [file name]: AgentCommissionRepository.java
package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.AgentCommission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AgentCommissionRepository extends JpaRepository<AgentCommission, Long> {

    Page<AgentCommission> findByIdAgent(Long idAgent, Pageable pageable);

    @Query("SELECT ac FROM AgentCommission ac WHERE ac.idAgent = :idAgent " +
            "AND (:startDate IS NULL OR ac.dateAttribution >= :startDate) " +
            "AND (:endDate IS NULL OR ac.dateAttribution <= :endDate) " +
            "AND (:paidOnly IS NULL OR (:paidOnly = true AND ac.status = 'paid') OR (:paidOnly = false AND ac.status = 'pending'))")
    Page<AgentCommission> findByAgentWithFilters(
            @Param("idAgent") Long idAgent,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("paidOnly") Boolean paidOnly,
            Pageable pageable);

    @Query("SELECT COALESCE(SUM(ac.montant), 0) FROM AgentCommission ac WHERE ac.idAgent = :idAgent AND ac.status = 'paid'")
    BigDecimal getTotalPaidCommissions(@Param("idAgent") Long idAgent);

    @Query("SELECT COALESCE(SUM(ac.montant), 0) FROM AgentCommission ac WHERE ac.idAgent = :idAgent AND ac.status = 'pending'")
    BigDecimal getTotalPendingCommissions(@Param("idAgent") Long idAgent);

    @Query("SELECT COALESCE(SUM(ac.montant), 0) FROM AgentCommission ac WHERE ac.idAgent = :idAgent")
    BigDecimal getTotalEarnedCommissions(@Param("idAgent") Long idAgent);

    @Modifying
    @Query("UPDATE AgentCommission ac SET ac.status = 'paid' WHERE ac.idAgent = :idAgent AND ac.status = 'pending'")
    int markAllPendingAsPaid(@Param("idAgent") Long idAgent);

    List<AgentCommission> findByIdAgentAndStatus(Long idAgent, String status);
}