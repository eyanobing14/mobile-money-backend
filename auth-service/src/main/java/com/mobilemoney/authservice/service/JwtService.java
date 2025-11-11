package com.mobilemoney.authservice.service;

import com.mobilemoney.authservice.entity.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.security.MessageDigest;
import java.util.Date;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwtService {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-expiry}")
    private long accessExpiry;

    @Value("${jwt.refresh-expiry}")
    private long refreshExpiry;

    // ✅ CORRECTION : Hash la clé au lieu de la tronquer
    private SecretKey getSigningKey() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashedKey = digest.digest(secret.getBytes());
            return Keys.hmacShaKeyFor(hashedKey);
        } catch (Exception e) {
            throw new RuntimeException("Erreur création clé de signature", e);
        }
    }

    public String generateAccessToken(User user) {
        return Jwts.builder()
                .subject(user.getIdUser().toString())
                .claim("role", user.getRole())
                .claim("username", user.getUsername())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + accessExpiry))
                .signWith(getSigningKey())
                .compact();
    }

    public Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean validateToken(String token) {
        try {
            extractClaims(token);
            return true;
        } catch (ExpiredJwtException e) {
            log.warn("🔐 Token expiré");
            return false;
        } catch (JwtException e) {
            log.warn("🔐 Token invalide: {}", e.getMessage());
            return false;
        } catch (Exception e) {
            log.warn("🔐 Erreur validation token: {}", e.getMessage());
            return false;
        }
    }

    public static class TokenValidationResult {
        private final boolean valid;
        private final Claims claims;
        private final String message;

        public TokenValidationResult(boolean valid, Claims claims, String message) {
            this.valid = valid;
            this.claims = claims;
            this.message = message;
        }

        public boolean isValid() { return valid; }
        public Claims getClaims() { return claims; }
        public String getMessage() { return message; }
    }

    public TokenValidationResult validateTokenDetailed(String token) {
        try {
            // Étape 1 : Validation JJWT
            Claims claims = extractClaims(token);

            // Étape 2 : Vérification manuelle
            if (!verifySignatureManually(token)) {
                log.error("🚨 ALERTE: Signature manuelle échouée");
                return new TokenValidationResult(false, null, "Signature invalide");
            }

            // Vérifications supplémentaires...
            if (claims.getExpiration().before(new Date())) {
                return new TokenValidationResult(false, null, "Token expiré");
            }

            return new TokenValidationResult(true, claims, "Token valide");

        } catch (ExpiredJwtException e) {
            return new TokenValidationResult(false, null, "Token expiré");
        } catch (JwtException e) {
            return new TokenValidationResult(false, null, "Token invalide: " + e.getMessage());
        }
    }

    public String getUserIdFromToken(String token) {
        return extractClaims(token).getSubject();
    }

    public String getRoleFromToken(String token) {
        return extractClaims(token).get("role", String.class);
    }

    public String generateRefreshToken(User user) {
        return Jwts.builder()
                .subject(user.getIdUser().toString())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + refreshExpiry))
                .signWith(getSigningKey())
                .compact();
    }

    public String generatePasswordResetToken(User user) {
        return Jwts.builder()
                .subject(user.getIdUser().toString())
                .claim("purpose", "password_reset")
                .claim("email", user.getEmail())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 900000)) // 15 min
                .signWith(getSigningKey())
                .compact();
    }

    public boolean isPasswordResetToken(String token) {
        try {
            Claims claims = extractClaims(token);
            return "password_reset".equals(claims.get("purpose"));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean verifySignatureManually(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) return false;

            String header = parts[0];
            String payload = parts[1];
            String receivedSignature = parts[2];

            String data = header + "." + payload;
            String computedSignature = computeSignature(data);

            return secureCompare(receivedSignature, computedSignature);
        } catch (Exception e) {
            log.error("❌ Erreur vérification manuelle: {}", e.getMessage());
            return false;
        }
    }

    private String computeSignature(String data) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(getSigningKey());
            byte[] signatureBytes = mac.doFinal(data.getBytes());
            return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(signatureBytes);
        } catch (Exception e) {
            throw new RuntimeException("Erreur calcul signature", e);
        }
    }

    private boolean secureCompare(String a, String b) {
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }
}