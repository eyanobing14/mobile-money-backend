// JwtUtilTest.java corrigé
package com.mobilemoney.userservice.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private JwtUtil jwtUtil;
    private String validToken;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();

        // ✅ UTILISEZ EXACTEMENT LE MÊME SECRET QUE DANS JwtUtil
        String secret = "test-secret-key-for-jwt-validation-1234567890";
        ReflectionTestUtils.setField(jwtUtil, "secret", secret);

        // ✅ Générez le token AVEC LA MÊME MÉTHODE que JwtUtil
        SecretKey key = getSigningKeyForTest(secret);

        // Génération d'un token de test
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", "client");
        claims.put("username", "testuser");

        validToken = Jwts.builder()
                .subject("123")
                .claims(claims)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(key)
                .compact();
    }

    // ✅ COPIEZ LA MÊME LOGIQUE QUE JwtUtil.getSigningKey()
    private SecretKey getSigningKeyForTest(String secret) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hashedKey = digest.digest(secret.getBytes());
            return Keys.hmacShaKeyFor(hashedKey);
        } catch (Exception e) {
            throw new RuntimeException("Erreur création clé de signature", e);
        }
    }

    @Test
    void validateTokenLocally_ValidToken_ShouldReturnTrue() {
        // Act
        boolean isValid = jwtUtil.validateTokenLocally(validToken);

        // Assert
        assertTrue(isValid, "Un token valide doit être accepté");
    }

    @Test
    void validateTokenLocally_InvalidToken_ShouldReturnFalse() {
        // Arrange
        String invalidToken = validToken + "tampered";

        // Act
        boolean isValid = jwtUtil.validateTokenLocally(invalidToken);

        // Assert
        assertFalse(isValid, "Un token modifié doit être rejeté");
    }

    @Test
    void getUserIdFromToken_ValidToken_ShouldReturnUserId() {
        // Act
        String userId = jwtUtil.getUserIdFromToken(validToken);

        // Assert
        assertEquals("123", userId);
    }

    @Test
    void getRoleFromToken_ValidToken_ShouldReturnRole() {
        // Act
        String role = jwtUtil.getRoleFromToken(validToken);

        // Assert
        assertEquals("client", role);
    }
}