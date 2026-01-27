package com.mobilemoney.authservice.service;

import com.mobilemoney.authservice.entity.RefreshToken;
import com.mobilemoney.authservice.entity.User;
import com.mobilemoney.authservice.repository.RefreshTokenRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepo refreshTokenRepo;

    @Value("${jwt.refresh-expiry}")
    private long refreshExpiry;

    @Transactional
    public String createRefreshToken(User user) {
        String token = generateUniqueToken();
        LocalDateTime expiryDate = LocalDateTime.now().plusSeconds(refreshExpiry / 1000);

        // APPROCHE ULTRA-SIMPLE : UPSERT natif
        refreshTokenRepo.upsertToken(user.getIdUser(), token, expiryDate, LocalDateTime.now());

        return token;
    }

    @Transactional(readOnly = true)
    public RefreshToken verifyRefreshToken(String token) {
        RefreshToken refreshToken = refreshTokenRepo.findByToken(token)
                .orElseThrow(() -> new RuntimeException("Refresh token non trouvé"));

        if (refreshToken.isExpired()) {
            throw new RuntimeException("Refresh token expiré");
        }

        if (refreshToken.getRevoked()) {
            throw new RuntimeException("Refresh token révoqué");
        }

        return refreshToken;
    }

    @Transactional
    public void revokeToken(String token) {
        refreshTokenRepo.revokeByToken(token, LocalDateTime.now());
    }

    @Transactional
    public void revokeAllUserTokens(Long userId) {
        refreshTokenRepo.revokeByUserId(userId, LocalDateTime.now());
    }

    @Scheduled(fixedRate = 3600000)
    @Transactional
    public void cleanupExpiredTokens() {
        refreshTokenRepo.deleteExpiredTokens(LocalDateTime.now());
    }

    private String generateUniqueToken() {
        return UUID.randomUUID().toString() + "-" + System.currentTimeMillis();
    }
}