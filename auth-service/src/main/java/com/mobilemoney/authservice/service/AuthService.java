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
                .build();

        return userRepo.save(user);
    }

    public TokenResponse login(LoginRequest req) {
        User user = userRepo.findByPhone(req.identifier())
                .or(() -> userRepo.findByUsername(req.identifier()))
                .or(() -> userRepo.findByEmail(req.identifier()))
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        if (!user.isActive()) {
            throw new RuntimeException("Compte désactivé");
        }

        // Déterminer quel credential vérifier selon le rôle
        String storedCredential = getStoredCredentialForRole(user);
        if (!passwordEncoder.matches(req.credential(), storedCredential)) {
            throw new RuntimeException("Identifiants incorrects");
        }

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

    // NOUVELLE MÉTHODE AVEC CREDENTIAL
    public TokenResponse refreshToken(String refreshToken, String credential) {
        // 1. Valider le refresh token
        if (!jwtService.validateToken(refreshToken)) {
            throw new RuntimeException("Refresh token invalide");
        }

        // 2. Extraire l'ID utilisateur
        String userId = jwtService.getUserIdFromToken(refreshToken);
        User user = userRepo.findById(Long.valueOf(userId))
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        // 3. VÉRIFICATION DU CREDENTIAL (NOUVEAU)
        if (!validateCredential(user, credential)) {
            throw new RuntimeException("Credential incorrect");
        }

        // 4. Vérifier que le compte est actif
        if (!user.isActive()) {
            throw new RuntimeException("Compte désactivé");
        }

        // 5. Générer NOUVEL access token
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