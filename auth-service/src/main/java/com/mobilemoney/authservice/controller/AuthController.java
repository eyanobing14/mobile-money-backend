package com.mobilemoney.authservice.controller;

import com.mobilemoney.authservice.dto.*;
import com.mobilemoney.authservice.entity.User;
import com.mobilemoney.authservice.repository.UserRepo;
import com.mobilemoney.authservice.service.AuthService;
import com.mobilemoney.authservice.service.JwtService;
import com.mobilemoney.authservice.service.PasswordResetService;
import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth/v1")
@RequiredArgsConstructor
@Tag(name = "Authentification", description = "API de gestion de l'authentification")
public class AuthController {
    private final AuthService authService;
    private final JwtService jwtService;
    private final PasswordResetService passwordResetService;
    private final UserRepo userRepo;

    @PostMapping("/register/client-marchand")
    @Operation(summary = "Créer un compte client ou marchand", description = "Auto-inscription pour clients et marchands")
    public ResponseEntity<?> registerClientMarchand(@Valid @RequestBody RegisterRequest req) {
        // Valider que le rôle est soit client soit marchand
        if (!"client".equals(req.role()) && !"marchand".equals(req.role())) {
            throw new RuntimeException("Cette route est réservée aux clients et marchands");
        }
        var user = authService.registerClientMarchand(req);
        return ResponseEntity.status(201)
                .body(Map.of("id_user", user.getIdUser(), "message", "Compte créé avec succès"));
    }

    @PostMapping("/register/agent")
    @Operation(summary = "Créer un compte agent", description = "Création d'un agent par un admin")
    public ResponseEntity<?> registerAgent(@Valid @RequestBody RegisterRequest req,
                                           @RequestHeader("Authorization") String authHeader) {
        if (!"agent".equals(req.role())) {
            throw new RuntimeException("Cette route est réservée aux agents");
        }
        var user = authService.registerAgent(req, authHeader);
        return ResponseEntity.status(201)
                .body(Map.of("id_user", user.getIdUser(), "message", "Agent créé avec succès"));
    }

    @PostMapping("/register/admin")
    @Operation(summary = "Créer un compte admin", description = "Création d'un admin par un super_admin")
    public ResponseEntity<?> registerAdmin(@Valid @RequestBody RegisterRequest req,
                                           @RequestHeader("Authorization") String authHeader) {
        if (!"admin".equals(req.role())) {
            throw new RuntimeException("Cette route est réservée aux admins");
        }
        var user = authService.registerAdmin(req, authHeader);
        return ResponseEntity.status(201)
                .body(Map.of("id_user", user.getIdUser(), "message", "Admin créé avec succès"));
    }

    @PostMapping("/login")
    @Operation(summary = "Se connecter", description = "Retourne Access Token (15 min) + Refresh Token (30 jours)")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    @PostMapping("/token/refresh")
    @Operation(summary = "Rafraîchir l'Access Token",
            description = "Envoie le refresh_token + credential (PIN/password) pour obtenir un nouvel access_token")
    public ResponseEntity<TokenResponse> refreshToken(@Valid @RequestBody RefreshRequest req) {
        return ResponseEntity.ok(authService.refreshToken(req.refresh_token(), req.credential()));
    }

    @PostMapping("/logout")
    @Operation(summary = "Se déconnecter", description = "Révoque le refresh token actuel")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String authHeader) {
        String refreshToken = extractTokenFromHeader(authHeader);
        authService.logout(refreshToken);
        return ResponseEntity.noContent().build();
    }

//    @PostMapping("/logout-all")
//    @Operation(summary = "Déconnexion de tous les appareils", description = "Révoque tous les refresh tokens de l'utilisateur")
//    public ResponseEntity<Void> logoutAll(@RequestHeader("Authorization") String authHeader) {
//        String accessToken = extractTokenFromHeader(authHeader);
//        String userId = jwtService.getUserIdFromToken(accessToken);
//        authService.logoutAllDevices(Long.valueOf(userId));
//        return ResponseEntity.noContent().build();
//    }

    private String extractTokenFromHeader(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        throw new RuntimeException("Token manquant ou invalide dans l'en-tête Authorization");
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex) {
        ErrorResponse error = new ErrorResponse(
                "auth_error",
                ex.getMessage(),
                LocalDateTime.now().toString()
        );
        return ResponseEntity.badRequest().body(error);
    }

    @PostMapping("/password-reset/request")
    @Operation(summary = "Demander un reset de mot de passe",
            description = "Envoie un OTP par email à l'utilisateur administrateur")
    public ResponseEntity<Void> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.requestPasswordReset(request);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password-reset/verify")
    @Operation(summary = "Vérifier l'OTP",
            description = "Vérifie l'OTP reçu par email et retourne un token pour le reset")
    public ResponseEntity<Map<String, String>> verifyOTP(@Valid @RequestBody PasswordResetVerify request) {
        Map<String, String> response = passwordResetService.verifyOTP(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/password-reset/confirm")
    @Operation(summary = "Confirmer le reset",
            description = "Utilise le token d'autorisation (Bearer) pour définir un nouveau credential (PIN ou Password selon le rôle)")
    public ResponseEntity<Map<String, String>> confirmPasswordReset(
            @RequestHeader("Authorization") String authHeader,
            @Valid @RequestBody CredentialResetConfirm request) {

        passwordResetService.confirmPasswordReset(authHeader, request);

        Map<String, String> response = new HashMap<>();
        response.put("message", "Credential réinitialisé avec succès");
        response.put("type", "Votre " + (request.newCredential().length() <= 6 ? "PIN" : "mot de passe") + " a été mis à jour");

        return ResponseEntity.ok(response);
    }

    @PostMapping("/validate-token")
    @Operation(summary = "Valider un token JWT (pour communication inter-services)")
    public ResponseEntity<TokenValidationResponse> validateToken(@RequestBody TokenValidationRequest request) {
        JwtService.TokenValidationResult result = jwtService.validateTokenDetailed(request.token());

        if (result.isValid()) {
            Claims claims = result.getClaims();

            User user = userRepo.findById(Long.valueOf(claims.getSubject()))
                    .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

            if (Boolean.FALSE.equals(user.getIsActive())) {
                return ResponseEntity.ok(new TokenValidationResponse(
                        false, null, null, null, null, false,
                        "Compte désactivé", LocalDateTime.now()
                ));
            }

            return ResponseEntity.ok(new TokenValidationResponse(
                    true,
                    user.getIdUser(),
                    user.getRole(),
                    user.getUsername(),
                    user.getEmail(),
                    user.getIsActive(),
                    result.getMessage(),
                    LocalDateTime.now()
            ));

        } else {
            return ResponseEntity.ok(new TokenValidationResponse(
                    false, null, null, null, null, null,
                    result.getMessage(),
                    LocalDateTime.now()
            ));
        }
    }
}