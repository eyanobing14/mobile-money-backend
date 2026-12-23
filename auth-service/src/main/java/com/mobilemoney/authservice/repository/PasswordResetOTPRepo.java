package com.mobilemoney.authservice.repository;

import com.mobilemoney.authservice.entity.PasswordResetOTP;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PasswordResetOTPRepo extends JpaRepository<PasswordResetOTP, Long> {

    Optional<PasswordResetOTP> findByToken(String token);

    List<PasswordResetOTP> findByUser_IdUserAndUsedFalse(Long idUser);

    @Modifying
    @Query("UPDATE PasswordResetOTP prot SET prot.used = true WHERE prot.user.idUser = :userId")
    void invalidateUserOTPs(@Param("userId") Long userId);

    // CORRECTION: Retourne void au lieu de int
    @Modifying
    @Query("DELETE FROM PasswordResetOTP prot WHERE prot.expiryDate < :dateTime")
    void deleteExpiredOTPs(@Param("dateTime") LocalDateTime dateTime);

    // NOUVEAU: Supprime les OTPs utilisés
    @Modifying
    @Query("DELETE FROM PasswordResetOTP prot WHERE prot.used = true")
    void deleteUsedOTPs();

    // NOUVEAU: Supprime tous les OTPs d'un utilisateur
    @Modifying
    @Query("DELETE FROM PasswordResetOTP prot WHERE prot.user.idUser = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);

    @Query("SELECT prot FROM PasswordResetOTP prot WHERE prot.used = false AND prot.expiryDate > :now")
    List<PasswordResetOTP> findActiveOTPs(@Param("now") LocalDateTime now);

    // NOUVEAU: Compte les OTPs expirés (pour le logging)
    @Query("SELECT COUNT(prot) FROM PasswordResetOTP prot WHERE prot.expiryDate < :dateTime")
    long countExpiredOTPs(@Param("dateTime") LocalDateTime dateTime);

    // NOUVEAU: Compte les OTPs utilisés (pour le logging)
    @Query("SELECT COUNT(prot) FROM PasswordResetOTP prot WHERE prot.used = true")
    long countUsedOTPs();
}