// [file name]: TransactionRepository.java
package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    // Recherche pour l'utilisateur connecté
    @Query("SELECT t FROM Transaction t WHERE t.idSender = :userId OR t.idReceiver = :userId")
    Page<Transaction> findByUserId(@Param("userId") Long userId, Pageable pageable);

    // Recherche avec filtres avancés pour l'utilisateur
    @Query("SELECT t FROM Transaction t WHERE (t.idSender = :userId OR t.idReceiver = :userId) " +
            "AND (:type IS NULL OR t.type = :type) " +
            "AND (:status IS NULL OR t.status = :status) " +
            "AND (:startDate IS NULL OR t.date >= :startDate) " +
            "AND (:endDate IS NULL OR t.date <= :endDate) " +
            "AND (:minAmount IS NULL OR t.montant >= :minAmount) " +
            "AND (:maxAmount IS NULL OR t.montant <= :maxAmount)")
    Page<Transaction> findUserTransactionsWithFilters(
            @Param("userId") Long userId,
            @Param("type") String type,
            @Param("status") String status,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("minAmount") BigDecimal minAmount,
            @Param("maxAmount") BigDecimal maxAmount,
            Pageable pageable);

    // Recherche admin avec tous les filtres
    @Query("SELECT t FROM Transaction t WHERE " +
            "(:type IS NULL OR t.type = :type) " +
            "AND (:status IS NULL OR t.status = :status) " +
            "AND (:agentId IS NULL OR t.idAgentImplique = :agentId) " +
            "AND (:startDate IS NULL OR t.date >= :startDate) " +
            "AND (:endDate IS NULL OR t.date <= :endDate) " +
            "AND (:minAmount IS NULL OR t.montant >= :minAmount) " +
            "AND (:maxAmount IS NULL OR t.montant <= :maxAmount)")
    Page<Transaction> findAllWithFilters(
            @Param("type") String type,
            @Param("status") String status,
            @Param("agentId") Long agentId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("minAmount") BigDecimal minAmount,
            @Param("maxAmount") BigDecimal maxAmount,
            Pageable pageable);

    // Statistiques pour le dashboard admin
    @Query("SELECT COUNT(t), COALESCE(SUM(t.montant), 0), COALESCE(SUM(t.frais), 0) " +
            "FROM Transaction t WHERE t.status = 'completed' " +
            "AND t.date BETWEEN :startDate AND :endDate")
    Object[] getTransactionStats(@Param("startDate") LocalDateTime startDate,
                                 @Param("endDate") LocalDateTime endDate);

    // Dernière transaction d'un utilisateur
    @Query("SELECT t FROM Transaction t WHERE (t.idSender = :userId OR t.idReceiver = :userId) " +
            "ORDER BY t.date DESC LIMIT 1")
    Optional<Transaction> findLastTransactionByUserId(@Param("userId") Long userId);

    // Nombre total de transactions d'un utilisateur
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.idSender = :userId OR t.idReceiver = :userId")
    Long countTransactionsByUserId(@Param("userId") Long userId);
}