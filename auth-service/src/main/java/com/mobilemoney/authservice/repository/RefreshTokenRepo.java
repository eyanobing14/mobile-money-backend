package com.mobilemoney.authservice.repository;

import com.mobilemoney.authservice.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface RefreshTokenRepo extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByToken(String token);

    Optional<RefreshToken> findByUser_IdUser(Long userId);

    // UPSERT natif pour éviter tout conflit
    @Modifying
    @Query(value = """
        INSERT INTO refresh_tokens (id, token, expiry_date, created_at, revoked) 
        VALUES (:userId, :token, :expiryDate, :createdAt, false)
        ON CONFLICT (id) 
        DO UPDATE SET 
            token = EXCLUDED.token,
            expiry_date = EXCLUDED.expiry_date,
            created_at = EXCLUDED.created_at,
            revoked = false,
            revoked_at = NULL
    """, nativeQuery = true)
    void upsertToken(@Param("userId") Long userId,
                     @Param("token") String token,
                     @Param("expiryDate") LocalDateTime expiryDate,
                     @Param("createdAt") LocalDateTime createdAt);

    // Révoquer par token
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revoked = true, rt.revokedAt = :revokedAt WHERE rt.token = :token")
    void revokeByToken(@Param("token") String token, @Param("revokedAt") LocalDateTime revokedAt);

    // Révoquer par user ID
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revoked = true, rt.revokedAt = :revokedAt WHERE rt.user.idUser = :userId")
    void revokeByUserId(@Param("userId") Long userId, @Param("revokedAt") LocalDateTime revokedAt);

    // Supprimer les tokens expirés
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.expiryDate < :now")
    void deleteExpiredTokens(@Param("now") LocalDateTime now);
}