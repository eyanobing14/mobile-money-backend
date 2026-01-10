// JwtUtilPureUnitTest.java
package com.mobilemoney.userservice.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.security.MessageDigest;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilPureUnitTest {

    private JwtUtil jwtUtil;
    private SecretKey secretKey;
    private String validToken;

    @BeforeEach
    void setUp() throws Exception {
        jwtUtil = new JwtUtil();

        // Simulation de @Value("${jwt.secret}")
        String secret = "test-secret-key-for-jwt-validation-1234567890";

        // Utilise la réflexion pour injecter le secret (comme Spring le ferait)
        var field = JwtUtil.class.getDeclaredField("secret");
        field.setAccessible(true);
        field.set(jwtUtil, secret);

        // Création de la clé de la même manière que JwtUtil
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashedKey = digest.digest(secret.getBytes());
        secretKey = Keys.hmacShaKeyFor(hashedKey);

        // Génération d'un token valide
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", "admin");
        claims.put("username", "adminUser");

        validToken = Jwts.builder()
                .subject("123")
                .claims(claims)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(secretKey)
                .compact();
    }

    @Test
    void validateTokenLocally_WithValidToken_ShouldReturnTrue() {
        // Act
        boolean isValid = jwtUtil.validateTokenLocally(validToken);

        // Assert
        assertTrue(isValid, "Un token correctement signé doit être valide");
    }

    @Test
    void validateTokenLocally_WithTamperedToken_ShouldReturnFalse() {
        // Arrange
        String tamperedToken = validToken.substring(0, validToken.length() - 5) + "xxxxx";

        // Act
        boolean isValid = jwtUtil.validateTokenLocally(tamperedToken);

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
        assertEquals("admin", role);
    }

    @Test
    void getUsernameFromToken_ValidToken_ShouldReturnUsername() {
        // Act
        String username = jwtUtil.getUsernameFromToken(validToken);

        // Assert
        assertEquals("adminUser", username);
    }

    @Test
    void validateTokenLocally_WithExpiredToken_ShouldReturnFalse() throws Exception {
        // Arrange - Création d'un token expiré
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", "client");

        String expiredToken = Jwts.builder()
                .subject("456")
                .claims(claims)
                .issuedAt(new Date(System.currentTimeMillis() - 7200000)) // Il y a 2h
                .expiration(new Date(System.currentTimeMillis() - 3600000)) // Expiré il y a 1h
                .signWith(secretKey)
                .compact();

        // Act
        boolean isValid = jwtUtil.validateTokenLocally(expiredToken);

        // Assert
        assertFalse(isValid, "Un token expiré doit être rejeté");
    }

    @Test
    void validateTokenLocally_WithEmptyToken_ShouldReturnFalse() {
        // Act
        boolean isValid = jwtUtil.validateTokenLocally("");

        // Assert
        assertFalse(isValid, "Un token vide doit être rejeté");
    }

    @Test
    void validateTokenLocally_WithNullToken_ShouldReturnFalse() {
        // Act
        boolean isValid = jwtUtil.validateTokenLocally(null);

        // Assert
        assertFalse(isValid, "Un token null doit être rejeté");
    }
}