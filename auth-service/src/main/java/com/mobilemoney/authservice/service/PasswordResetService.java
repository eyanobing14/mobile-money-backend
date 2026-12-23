package com.mobilemoney.authservice.service;

import com.mobilemoney.authservice.dto.CredentialResetConfirm;
import com.mobilemoney.authservice.dto.PasswordResetRequest;
import com.mobilemoney.authservice.dto.PasswordResetVerify;
import com.mobilemoney.authservice.entity.PasswordResetOTP;
import com.mobilemoney.authservice.entity.User;
import com.mobilemoney.authservice.repository.PasswordResetOTPRepo;
import com.mobilemoney.authservice.repository.UserRepo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepo userRepo;
    private final PasswordResetOTPRepo passwordResetOTPRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final RefreshTokenService refreshTokenService;

    @Value("${app.password-reset.otp-expiry:600000}") // 10 minutes
    private long otpExpiry;

    private static final String OTP_CHARS = "0123456789";
    private static final int OTP_LENGTH = 6;
    private final SecureRandom random = new SecureRandom();

    @Transactional
    public void requestPasswordReset(PasswordResetRequest request) {
        String email = request.email().toLowerCase().trim();

        // Trouver l'utilisateur par email
        Optional<User> userOpt = userRepo.findByEmail(email);

        // Ne pas révéler si l'email existe ou non (sécurité)
        if (userOpt.isEmpty()) {
            log.warn("Tentative de reset pour email non trouvé: {}", email);
            simulateEmailSending();
            return;
        }

        User user = userOpt.get();

        // Vérifier que l'utilisateur a bien un email pour recevoir l'OTP
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("Utilisateur sans email: {} - {}", user.getIdUser(), user.getUsername());
            simulateEmailSending();
            return;
        }

        // Invalider les anciens OTPs
        passwordResetOTPRepo.invalidateUserOTPs(user.getIdUser());

        // Générer OTP
        String otp = generateOTP();
        String otpHash = passwordEncoder.encode(otp);

        // Générer token JWT temporaire
        String token = jwtService.generatePasswordResetToken(user);

        LocalDateTime expiryDate = LocalDateTime.now().plusSeconds(otpExpiry / 1000);

        PasswordResetOTP resetOTP = PasswordResetOTP.builder()
                .token(token)
                .user(user)
                .otpHash(otpHash)
                .expiryDate(expiryDate)
                .used(false)
                .createdAt(LocalDateTime.now())
                .build();

        passwordResetOTPRepo.save(resetOTP);

        // Envoyer OTP par email
        emailService.sendPasswordResetOTP(user.getEmail(), otp);

        log.info("OTP de reset généré pour user: {} - {} (rôle: {})",
                user.getIdUser(), user.getEmail(), user.getRole());
    }

    @Transactional
    public Map<String, String> verifyOTP(PasswordResetVerify request) {
        String rawOtp = request.otp().trim();

        // Trouver tous les OTPs actifs
        LocalDateTime now = LocalDateTime.now();
        var activeOtps = passwordResetOTPRepo.findActiveOTPs(now);

        // Chercher l'OTP correspondant
        Optional<PasswordResetOTP> otpOpt = activeOtps.stream()
                .filter(otp -> passwordEncoder.matches(rawOtp, otp.getOtpHash()))
                .findFirst();

        if (otpOpt.isEmpty()) {
            log.warn("Tentative de vérification OTP invalide: {}", rawOtp);
            throw new RuntimeException("OTP invalide, expiré ou déjà utilisé");
        }

        PasswordResetOTP resetOTP = otpOpt.get();
        User user = resetOTP.getUser();

        // Marquer l'OTP comme utilisé
        resetOTP.setUsed(true);
        passwordResetOTPRepo.save(resetOTP);

        // Régénérer un token JWT pour la confirmation
        String resetToken = jwtService.generatePasswordResetToken(user);

        Map<String, String> response = new HashMap<>();
        response.put("message", "OTP vérifié avec succès");
        response.put("reset_token", resetToken);

        log.info("OTP vérifié pour user: {}", user.getIdUser());
        return response;
    }

    @Transactional
    public void confirmPasswordReset(String authHeader, @Valid CredentialResetConfirm request) {
        // Extraire le token du header
        String token = extractTokenFromHeader(authHeader);

        // Valider le token JWT
        if (!jwtService.validateToken(token)) {
            throw new RuntimeException("Token de reset invalide");
        }

        if (!jwtService.isPasswordResetToken(token)) {
            throw new RuntimeException("Token non valide pour le reset de mot de passe");
        }

        String userId = jwtService.getUserIdFromToken(token);
        User user = userRepo.findById(Long.valueOf(userId))
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        // Déterminer si on reset PIN ou Password selon le rôle
        String newCredential = request.newCredential();

        boolean isClientRole = user.getRole().equals("client") ||
                user.getRole().equals("marchand") ||
                user.getRole().equals("agent");

        boolean isAdminRole = user.getRole().equals("admin") ||
                user.getRole().equals("super_admin");

        if (isClientRole) {
            // Validation et reset du PIN
            if (!newCredential.matches("^[0-9]{4,6}$")) {
                throw new RuntimeException("Le PIN doit contenir 4 à 6 chiffres");
            }
            user.setPinHash(passwordEncoder.encode(newCredential));
            log.info("PIN reset pour user: {} (rôle: {})", user.getIdUser(), user.getRole());

        } else if (isAdminRole) {
            // Validation et reset du password
            if (newCredential.length() < 8) {
                throw new RuntimeException("Le mot de passe doit contenir au moins 8 caractères");
            }
            user.setPasswordHash(passwordEncoder.encode(newCredential));
            log.info("Password reset pour user: {} (rôle: {})", user.getIdUser(), user.getRole());

        } else {
            throw new RuntimeException("Rôle non supporté pour le reset: " + user.getRole());
        }

        userRepo.save(user);

        // SUPPRESSION IMMÉDIATE après reset réussi
        passwordResetOTPRepo.deleteAllByUserId(user.getIdUser());
        log.info("✅ Tous les OTPs supprimés pour user: {} après reset réussi", user.getIdUser());

        // Invalider tous les refresh tokens (déconnecter toutes les sessions)
        refreshTokenService.revokeAllUserTokens(user.getIdUser());

        log.info("Reset réussi pour user: {} - rôle: {}", user.getIdUser(), user.getRole());
    }

    @Scheduled(fixedRate = 300000) // Nettoyage toutes les 5 minutes
    @Transactional
    public void cleanupExpiredOTPs() {
        LocalDateTime now = LocalDateTime.now();

        // CORRECTION: Utiliser les méthodes de comptage avant suppression
        long expiredCount = passwordResetOTPRepo.countExpiredOTPs(now);
        long usedCount = passwordResetOTPRepo.countUsedOTPs();

        // Supprimer les OTPs expirés et utilisés
        if (expiredCount > 0) {
            passwordResetOTPRepo.deleteExpiredOTPs(now);
        }
        if (usedCount > 0) {
            passwordResetOTPRepo.deleteUsedOTPs();
        }

        if (expiredCount > 0 || usedCount > 0) {
            log.info("🧹 Nettoyage OTPs: {} expirés, {} utilisés supprimés", expiredCount, usedCount);
        }
    }

    private String generateOTP() {
        StringBuilder otp = new StringBuilder(OTP_LENGTH);
        for (int i = 0; i < OTP_LENGTH; i++) {
            otp.append(OTP_CHARS.charAt(random.nextInt(OTP_CHARS.length())));
        }
        return otp.toString();
    }

    private String extractTokenFromHeader(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        throw new RuntimeException("Token manquant ou invalide dans l'en-tête Authorization");
    }

    private void simulateEmailSending() {
        // Simuler le temps d'envoi d'email pour ne pas révéler d'information
        try {
            Thread.sleep(1000 + random.nextInt(1000)); // 1-2 secondes
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}