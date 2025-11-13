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

    @Modifying
    @Query("UPDATE Wallet w SET w.solde = w.solde + :amount, w.updatedAt = CURRENT_TIMESTAMP WHERE w.idUser = :userId")
    void incrementBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    @Modifying
    @Query("UPDATE Wallet w SET w.solde = w.solde - :amount, w.updatedAt = CURRENT_TIMESTAMP WHERE w.idUser = :userId AND w.solde >= :amount")
    int decrementBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    // ✅ CORRECTION : Retirer le Optional pour éviter les problèmes
    @Query("SELECT w.solde FROM Wallet w WHERE w.idUser = :userId")
    BigDecimal findBalanceByUserId(@Param("userId") Long userId);

    boolean existsByIdUser(Long idUser);

    @Query("SELECT w FROM Wallet w WHERE w.updatedAt >= :since ORDER BY w.updatedAt DESC")
    List<Wallet> findRecentlyUpdatedWallets(@Param("since") LocalDateTime since);

    // ✅ AJOUT : Méthode pour créer un wallet directement
    @Modifying
    @Query(value = "INSERT INTO wallet (id_user, solde, created_at, updated_at) " +
            "SELECT :userId, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP " +
            "WHERE NOT EXISTS (SELECT 1 FROM wallet WHERE id_user = :userId)",
            nativeQuery = true)
    int createWalletIfNotExists(@Param("userId") Long userId);
}