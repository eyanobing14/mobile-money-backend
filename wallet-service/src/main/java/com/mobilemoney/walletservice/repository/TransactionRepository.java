package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long>,
        JpaSpecificationExecutor<Transaction>,
        TransactionRepositoryCustom {

    // Recherche pour l'utilisateur connecté
    @Query("SELECT t FROM Transaction t WHERE t.idSender = :userId OR t.idReceiver = :userId")
    Page<Transaction> findByUserId(@Param("userId") Long userId, Pageable pageable);

    // Statistiques pour le dashboard admin
    @Query("SELECT COUNT(t), COALESCE(SUM(t.montant), 0), COALESCE(SUM(t.frais), 0) " +
            "FROM Transaction t WHERE t.date BETWEEN :startDate AND :endDate")
    Object[] getTransactionStats(@Param("startDate") LocalDateTime startDate,
                                 @Param("endDate") LocalDateTime endDate);

    // Dernière transaction d'un utilisateur
    @Query("SELECT t FROM Transaction t WHERE (t.idSender = :userId OR t.idReceiver = :userId) " +
            "ORDER BY t.date DESC")
    Optional<Transaction> findLastTransactionByUserId(@Param("userId") Long userId);

    // Nombre total de transactions d'un utilisateur
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.idSender = :userId OR t.idReceiver = :userId")
    Long countTransactionsByUserId(@Param("userId") Long userId);
}