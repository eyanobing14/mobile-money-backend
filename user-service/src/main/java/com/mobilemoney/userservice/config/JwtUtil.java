package com.mobilemoney.userservice.config;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.security.MessageDigest;
import java.util.Base64;

@Slf4j
@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    private SecretKey getSigningKey() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashedKey = digest.digest(secret.getBytes());
            return Keys.hmacShaKeyFor(hashedKey);
        } catch (Exception e) {
            throw new RuntimeException("Erreur création clé de signature", e);
        }
    }

    // ✅ VERSION CORRIGÉE : Validation renforcée
    public boolean validateTokenLocally(String token) {
        try {
            // Étape 1 : Validation JJWT standard
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token);

            // Étape 2 : VÉRIFICATION MANUELLE de la signature
            if (!verifySignatureManually(token)) {
                log.error("🚨 ALERTE: Signature manuelle échouée");
                return false;
            }

            return true;

        } catch (ExpiredJwtException e) {
            log.warn("🔐 Token expiré (local validation)");
            return false;
        } catch (JwtException e) {
            log.error("🚨 JWT Exception (local validation): {}", e.getMessage());
            return false;
        } catch (Exception e) {
            log.warn("🔐 Token invalide (local validation): {}", e.getMessage());
            return false;
        }
    }

    // ✅ VÉRIFICATION MANUELLE DE LA SIGNATURE
    private boolean verifySignatureManually(String token) {
        try {
            // Séparer le token en parties
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return false;
            }

            String header = parts[0];
            String payload = parts[1];
            String receivedSignature = parts[2];

            // Recréer la signature localement
            String data = header + "." + payload;
            String computedSignature = computeSignature(data);

            // Comparaison SÉCURISÉE (constant-time)
            return secureCompare(receivedSignature, computedSignature);

        } catch (Exception e) {
            log.error("❌ Erreur vérification manuelle: {}", e.getMessage());
            return false;
        }
    }

    // ✅ CALCUL DE SIGNATURE LOCAL
    private String computeSignature(String data) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(getSigningKey());
            byte[] signatureBytes = mac.doFinal(data.getBytes());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signatureBytes);
        } catch (Exception e) {
            throw new RuntimeException("Erreur calcul signature", e);
        }
    }

    // ✅ COMPARAISON SÉCURISÉE (constant-time)
    private boolean secureCompare(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }

        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }

    public String getUserIdFromToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.getSubject();
        } catch (Exception e) {
            log.error("❌ Impossible d'extraire l'user ID du token: {}", e.getMessage());
            return null;
        }
    }

    // Ajoutez ces méthodes dans JwtUtil.java :
    public String getRoleFromToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.get("role", String.class);
        } catch (Exception e) {
            log.error("❌ Impossible d'extraire le rôle du token: {}", e.getMessage());
            return null;
        }
    }

    public String getUsernameFromToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.get("username", String.class);
        } catch (Exception e) {
            log.error("❌ Impossible d'extraire le username du token: {}", e.getMessage());
            return null;
        }
    }
}