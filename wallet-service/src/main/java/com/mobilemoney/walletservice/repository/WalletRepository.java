package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.Wallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByIdUser(Long idUser);

    /**
     * Décrémente le solde de manière atomique
     * Retourne 1 si succès, 0 si solde insuffisant
     */
    @Modifying
    @Query("UPDATE Wallet w SET w.solde = w.solde - :amount, w.updatedAt = CURRENT_TIMESTAMP WHERE w.idUser = :userId AND w.solde >= :amount")
    int decrementBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    /**
     * Incrémente le solde de manière atomique
     */
    @Modifying
    @Query("UPDATE Wallet w SET w.solde = w.solde + :amount, w.updatedAt = CURRENT_TIMESTAMP WHERE w.idUser = :userId")
    void incrementBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    /**
     * Récupère le solde actuel
     */
    @Query("SELECT w.solde FROM Wallet w WHERE w.idUser = :userId")
    BigDecimal findBalanceByUserId(@Param("userId") Long userId);

    boolean existsByIdUser(Long idUser);

    @Query("SELECT w FROM Wallet w WHERE w.updatedAt >= :since ORDER BY w.updatedAt DESC")
    List<Wallet> findRecentlyUpdatedWallets(@Param("since") LocalDateTime since);
}