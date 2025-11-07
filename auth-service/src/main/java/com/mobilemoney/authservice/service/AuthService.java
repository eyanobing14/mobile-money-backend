package com.mobilemoney.authservice.service;

import com.mobilemoney.authservice.dto.*;
import com.mobilemoney.authservice.entity.User;
import com.mobilemoney.authservice.repository.UserRepo;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepo userRepo;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+[0-9]{8,15}$");
    private static final Pattern PIN_PATTERN = Pattern.compile("^[0-9]{4,6}$");
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_TIME_DURATION = 1; // 30 minutes

    @Transactional
    public User register(RegisterRequest req) {
        // Validation des champs
        if (!PHONE_PATTERN.matcher(req.phone()).matches()) {
            throw new RuntimeException("Format de téléphone invalide");
        }

        if (req.pin() != null && !PIN_PATTERN.matcher(req.pin()).matches()) {
            throw new RuntimeException("PIN doit contenir 4 à 6 chiffres");
        }

        // Vérification unicité
        if (userRepo.existsByPhone(req.phone())) {
            throw new RuntimeException("Numéro de téléphone déjà utilisé");
        }
        if (userRepo.existsByUsername(req.username())) {
            throw new RuntimeException("Nom d'utilisateur déjà pris");
        }
        if (req.email() != null && userRepo.existsByEmail(req.email())) {
            throw new RuntimeException("Email déjà utilisé");
        }

        // Validation rôle et credentials
        validateRoleAndCredentials(req.role(), req.pin(), req.password());

        // Construction de l'utilisateur
        var user = User.builder()
                .phone(req.phone())
                .username(req.username())
                .email(req.email())
                .role(req.role())
                .pinHash(req.pin() != null ? passwordEncoder.encode(req.pin()) : null)
                .passwordHash(req.password() != null ? passwordEncoder.encode(req.password()) : null)
                .isActive(true)
                .createdAt(LocalDateTime.now())
                .failedLoginAttempts(0)
                .accountLockedUntil(null)
                .build();

        return userRepo.save(user);
    }

    public TokenResponse login(LoginRequest req) {
        User user = userRepo.findByPhone(req.identifier())
                .or(() -> userRepo.findByUsername(req.identifier()))
                .or(() -> userRepo.findByEmail(req.identifier()))
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        // VÉRIFIER SI LE COMPTE EST BLOQUÉ
        if (isAccountLocked(user)) {
            throw new RuntimeException("Compte temporairement bloqué. Réessayez dans " +
                    getRemainingLockTime(user) + " minutes");
        }

        if (Boolean.FALSE.equals(user.getIsActive())) {
            throw new RuntimeException("Compte désactivé");
        }

        // Déterminer quel credential vérifier selon le rôle
        String storedCredential = getStoredCredentialForRole(user);
        boolean isCredentialValid = passwordEncoder.matches(req.credential(), storedCredential);

        if (!isCredentialValid) {
            // INCREMENTER les tentatives échouées
            handleFailedLoginAttempt(user);
            throw new RuntimeException("Identifiants incorrects. Tentatives restantes: " +
                    (MAX_FAILED_ATTEMPTS - getFailedAttempts(user)));
        }

        // RÉINITIALISER les tentatives échouées en cas de succès
        resetFailedLoginAttempts(user);

        // Mise à jour dernière connexion
        user.setLastLogin(LocalDateTime.now());
        userRepo.save(user);

        // Génération des tokens
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);

        return new TokenResponse(
                accessToken,
                refreshToken,
                "Bearer",
                900L, // 15 minutes en secondes
                2592000L, // 30 jours en secondes
                new UserResponse(user.getIdUser(), user.getRole(), user.getUsername())
        );
    }

    // MÉTHODE : Obtenir le nombre de tentatives (gère les null)
    private int getFailedAttempts(User user) {
        return user.getFailedLoginAttempts() != null ? user.getFailedLoginAttempts() : 0;
    }

    // MÉTHODE : Gérer les tentatives échouées avec mise à jour de is_active
    private void handleFailedLoginAttempt(User user) {
        int currentAttempts = getFailedAttempts(user);
        int newFailedAttempts = currentAttempts + 1;
        user.setFailedLoginAttempts(newFailedAttempts);

        if (newFailedAttempts >= MAX_FAILED_ATTEMPTS) {
            // Bloquer le compte pour 30 minutes et désactiver
            user.setAccountLockedUntil(LocalDateTime.now().plusMinutes(LOCK_TIME_DURATION));
            user.setIsActive(false); // Désactiver le compte
            user.setFailedLoginAttempts(0); // Reset pour éviter accumulation
        }

        userRepo.save(user);
    }

    // MÉTHODE : Réinitialiser les tentatives après succès
    private void resetFailedLoginAttempts(User user) {
        if (getFailedAttempts(user) > 0 || Boolean.FALSE.equals(user.getIsActive())) {
            user.setFailedLoginAttempts(0);
            user.setAccountLockedUntil(null);
            user.setIsActive(true); // Réactiver le compte
            userRepo.save(user);
        }
    }

    // MÉTHODE : Vérifier si le compte est bloqué avec gestion de is_active
    private boolean isAccountLocked(User user) {
        if (user.getAccountLockedUntil() == null) {
            // Si pas de verrouillage temporel, vérifier is_active
            if (Boolean.FALSE.equals(user.getIsActive())) {
                user.setIsActive(true); // Réactiver automatiquement
                userRepo.save(user);
            }
            return false;
        }

        if (LocalDateTime.now().isBefore(user.getAccountLockedUntil())) {
            // Pendant la période de verrouillage, is_active doit être false
            if (Boolean.TRUE.equals(user.getIsActive())) {
                user.setIsActive(false);
                userRepo.save(user);
            }
            return true;
        } else {
            // Débloquer automatiquement après expiration
            user.setAccountLockedUntil(null);
            user.setIsActive(true); // Réactiver le compte
            userRepo.save(user);
            return false;
        }
    }

    // MÉTHODE : Obtenir le temps de blocage restant
    private long getRemainingLockTime(User user) {
        if (user.getAccountLockedUntil() == null) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(user.getAccountLockedUntil())) {
            return java.time.Duration.between(now, user.getAccountLockedUntil()).toMinutes();
        } else {
            // Si le temps est écoulé, débloquer le compte
            user.setAccountLockedUntil(null);
            user.setIsActive(true);
            userRepo.save(user);
            return 0;
        }
    }

    // MÉTHODE REFRESH TOKEN AVEC CREDENTIAL
    public TokenResponse refreshToken(String refreshToken, String credential) {
        // 1. Valider le refresh token
        if (!jwtService.validateToken(refreshToken)) {
            throw new RuntimeException("Refresh token invalide");
        }

        // 2. Extraire l'ID utilisateur
        String userId = jwtService.getUserIdFromToken(refreshToken);
        User user = userRepo.findById(Long.valueOf(userId))
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        // 3. Vérifier si le compte est bloqué (cette méthode gère maintenant is_active)
        if (isAccountLocked(user)) {
            throw new RuntimeException("Compte temporairement bloqué. Réessayez dans " +
                    getRemainingLockTime(user) + " minutes");
        }

        // 4. Vérifier explicitement is_active après le déverrouillage automatique
        if (Boolean.FALSE.equals(user.getIsActive())) {
            throw new RuntimeException("Compte désactivé");
        }

        // 5. VÉRIFICATION DU CREDENTIAL
        if (!validateCredential(user, credential)) {
            throw new RuntimeException("Credential incorrect");
        }

        // 6. Générer NOUVEL access token
        String newAccessToken = jwtService.generateAccessToken(user);

        return new TokenResponse(
                newAccessToken,
                refreshToken, // On garde le même refresh token
                "Bearer",
                900L,
                2592000L,
                new UserResponse(user.getIdUser(), user.getRole(), user.getUsername())
        );
    }

    // MÉTHODE POUR VALIDER LE CREDENTIAL
    private boolean validateCredential(User user, String credential) {
        String storedCredential = getStoredCredentialForRole(user);
        return passwordEncoder.matches(credential, storedCredential);
    }

    private void validateRoleAndCredentials(String role, String pin, String password) {
        boolean isClientRole = role.equals("client") || role.equals("marchand") || role.equals("agent");
        boolean isAdminRole = role.equals("admin") || role.equals("super_admin");

        if (isClientRole && (pin == null || pin.isBlank())) {
            throw new RuntimeException("PIN requis pour les clients, marchands et agents");
        }

        if (isAdminRole && (password == null || password.isBlank())) {
            throw new RuntimeException("Mot de passe requis pour les administrateurs");
        }

        if (isAdminRole && password != null && password.length() < 8) {
            throw new RuntimeException("Le mot de passe doit contenir au moins 8 caractères");
        }
    }

    private String getStoredCredentialForRole(User user) {
        boolean isClientRole = user.getRole().equals("client") ||
                user.getRole().equals("marchand") ||
                user.getRole().equals("agent");

        return isClientRole ? user.getPinHash() : user.getPasswordHash();
    }
}