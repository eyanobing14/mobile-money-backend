// [file name]: PlatformEarningsRepository.java
package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.PlatformEarnings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Repository
public interface PlatformEarningsRepository extends JpaRepository<PlatformEarnings, Long> {

    @Query("SELECT COALESCE(SUM(pe.montantEarning), 0) FROM PlatformEarnings pe WHERE pe.statut = 'credited'")
    BigDecimal getTotalPlatformEarnings();

    @Query("SELECT COALESCE(SUM(pe.montantEarning), 0) FROM PlatformEarnings pe " +
            "WHERE pe.dateEarning BETWEEN :startDate AND :endDate AND pe.statut = 'credited'")
    BigDecimal getPlatformEarningsForPeriod(@Param("startDate") LocalDateTime startDate,
                                            @Param("endDate") LocalDateTime endDate);
}