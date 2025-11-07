package com.mobilemoney.authservice.controller;

import com.mobilemoney.authservice.dto.*;
import com.mobilemoney.authservice.service.AuthService;
import com.mobilemoney.authservice.service.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/auth/v1")
@RequiredArgsConstructor
@Tag(name = "Authentification", description = "API de gestion de l'authentification")
public class AuthController {
    private final AuthService authService;
    private final JwtService jwtService;

    @PostMapping("/register")
    @Operation(summary = "Créer un compte", description = "Crée un utilisateur dans la table users")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest req) {
        var user = authService.register(req);
        return ResponseEntity.status(201)
                .body(Map.of("id_user", user.getIdUser(), "message", "Compte créé avec succès"));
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

    @PostMapping("/logout-all")
    @Operation(summary = "Déconnexion de tous les appareils", description = "Révoque tous les refresh tokens de l'utilisateur")
    public ResponseEntity<Void> logoutAll(@RequestHeader("Authorization") String authHeader) {
        String accessToken = extractTokenFromHeader(authHeader);
        String userId = jwtService.getUserIdFromToken(accessToken);
        authService.logoutAllDevices(Long.valueOf(userId));
        return ResponseEntity.noContent().build();
    }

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
}