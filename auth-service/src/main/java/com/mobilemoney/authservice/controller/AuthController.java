package com.mobilemoney.authservice.controller;

import com.mobilemoney.authservice.dto.*;
import com.mobilemoney.authservice.service.AuthService;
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
    @Operation(summary = "Se déconnecter", description = "Révoque le refresh_token actuel")
    public ResponseEntity<Void> logout() {
        // Pour l'instant, simple retour 204 - implémentation de révocation à venir
        return ResponseEntity.noContent().build();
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