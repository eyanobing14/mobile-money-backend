package com.mobilemoney.userservice.controller;

import com.mobilemoney.userservice.config.CustomUserDetails;
import com.mobilemoney.userservice.dto.*;
import com.mobilemoney.userservice.entity.Client;
import com.mobilemoney.userservice.repository.ClientRepository;
import com.mobilemoney.userservice.repository.UserRepository;
import com.mobilemoney.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "User Service", description = "API de gestion des profils utilisateurs")
public class UserController {

    private final UserService userService;
    private final ClientRepository clientRepository;
    private final UserRepository   userRepository;

    // ENDPOINTS EXISTANTS (inchangés)
    @GetMapping("/me")
    @Operation(summary = "Récupérer mon profil complet")
    public ResponseEntity<UserProfileResponse> getMyProfile(@AuthenticationPrincipal CustomUserDetails userDetails) {
        UserProfileResponse profile = userService.getMyProfile(userDetails.getUserId());
        return ResponseEntity.ok(profile);
    }

    @PatchMapping("/me")
    @Operation(summary = "Mettre à jour mon profil (partiel)")
    public ResponseEntity<UserProfileResponse> updateMyProfile(
            @RequestBody @Valid UpdateProfileRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        UserProfileResponse updatedProfile = userService.updateMyProfile(userDetails.getUserId(), request);
        return ResponseEntity.ok(updatedProfile);
    }

    @GetMapping("/users/{idUser}")
    @Operation(summary = "Récupérer le profil d'un utilisateur (admin/super_admin uniquement)")
    public ResponseEntity<UserProfileResponse> getUserById(
            @PathVariable("idUser") Long idUser,
            @AuthenticationPrincipal CustomUserDetails requesterDetails) {
        UserProfileResponse profile = userService.getUserById(idUser, requesterDetails.getUserId());
        return ResponseEntity.ok(profile);
    }

    @PatchMapping("/users/{idUser}/status")
    @Operation(summary = "Activer/Désactiver un utilisateur (admin/super_admin)")
    public ResponseEntity<Map<String, Object>> toggleUserStatus(
            @PathVariable("idUser") Long idUser,
            @RequestBody @Valid ToggleStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails requesterDetails) {
        Map<String, Object> result = userService.toggleUserStatus(idUser, request.isActive(), requesterDetails.getUserId());
        return ResponseEntity.ok(result);
    }

    // NOUVEAUX ENDPOINTS - Recherche par code métier
    @GetMapping("/clients/code/{codeClient}")
    @Operation(summary = "Récupérer un client par son code")
    public ResponseEntity<UserProfileResponse> getClientByCode(@PathVariable String codeClient) {
        log.info("🔍 GET /api/v1/clients/code/{}", codeClient);
        UserProfileResponse response = userService.getClientByCode(codeClient);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/agents/code/{codeAgent}")
    @Operation(summary = "Récupérer un agent par son code")
    public ResponseEntity<UserProfileResponse> getAgentByCode(@PathVariable String codeAgent) {
        log.info("🔍 GET /api/v1/agents/code/{}", codeAgent);
        UserProfileResponse response = userService.getAgentByCode(codeAgent);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/marchands/code/{codeMarchand}")
    @Operation(summary = "Récupérer un marchand par son code")
    public ResponseEntity<UserProfileResponse> getMarchandByCode(@PathVariable String codeMarchand) {
        log.info("🔍 GET /api/v1/marchands/code/{}", codeMarchand);
        UserProfileResponse response = userService.getMarchandByCode(codeMarchand);
        return ResponseEntity.ok(response);
    }

    // Gestion des exceptions (inchangée)
    @ExceptionHandler(UserService.UserNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUserNotFound(UserService.UserNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("user_not_found", ex.getMessage()));
    }

    @ExceptionHandler(UserService.ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(UserService.ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("conflict", ex.getMessage()));
    }

    @ExceptionHandler(UserService.AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(UserService.AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ErrorResponse("access_denied", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex) {
        String errorMessage = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("validation_error", errorMessage));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("internal_error", "Une erreur interne est survenue"));
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> health = new HashMap<>();
        try {
            long userCount = userRepository.count();
            long clientCount = clientRepository.count();

            health.put("status", "UP");
            health.put("users", userCount);
            health.put("clients", clientCount);
            health.put("timestamp", LocalDateTime.now());

            return ResponseEntity.ok(health);

        } catch (Exception e) {
            health.put("status", "DOWN");
            health.put("error", e.getMessage());
            return ResponseEntity.status(500).body(health);
        }
    }

    @GetMapping("/test-client-simple/{codeClient}")
    public ResponseEntity<Map<String, Object>> testClientSuperSimple(@PathVariable String codeClient) {
        log.info("🧪 TEST SUPER SIMPLE CLIENT: {}", codeClient);

        Map<String, Object> response = new HashMap<>();

        try {
            // JUSTE le repository client, sans relations
            var clientOpt = clientRepository.findByCodeClient(codeClient);

            if (clientOpt.isPresent()) {
                Client client = clientOpt.get();
                // 🆕 NE PAS retourner l'objet Client entier, juste ses champs
                response.put("status", "success");
                response.put("id", client.getIdClient());
                response.put("code", client.getCodeClient());
                log.info("✅ CLIENT TROUVÉ: {}", client.getCodeClient());
            } else {
                response.put("status", "not_found");
                log.warn("❌ CLIENT NON TROUVÉ: {}", codeClient);
            }

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("❌ ERREUR CRITIQUE: {}", e.getMessage(), e);
            response.put("status", "error");
            response.put("error", e.getMessage());
            return ResponseEntity.status(500).body(response);
        }
    }

    @GetMapping("/test-db-connection")
    public ResponseEntity<Map<String, Object>> testDbConnection() {
        Map<String, Object> response = new HashMap<>();
        try {
            long userCount = userRepository.count();
            long clientCount = clientRepository.count();

            response.put("status", "success");
            response.put("database", "connected");
            response.put("user_count", userCount);
            response.put("client_count", clientCount);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("status", "error");
            response.put("database", "disconnected");
            response.put("error", e.getMessage());
            return ResponseEntity.status(500).body(response);
        }
    }

    @GetMapping("/test-client-repo/{codeClient}")
    @Transactional(readOnly = true) // OBLIGATOIRE ici
    public ResponseEntity<Map<String, Object>> testClientRepoOnly(@PathVariable String codeClient) {
        log.info("Début test ClientRepository pour codeClient: {}", codeClient);
        Map<String, Object> response = new HashMap<>();

        try {
            log.debug("Vérification existence du client");
            boolean exists = clientRepository.findByCodeClient(codeClient).isPresent();
            response.put("exists", exists);
            log.debug("Existence: {}", exists);

            log.debug("Comptage total des clients");
            long totalClients = clientRepository.count();
            response.put("total_clients", totalClients);
            log.debug("Total clients: {}", totalClients);

            if (exists) {
                log.debug("Récupération du client");
                Client client = clientRepository.findByCodeClient(codeClient).get();
                response.put("id", client.getIdClient());
                response.put("code", client.getCodeClient());
                log.info("Client trouvé: ID={}, Code={}", client.getIdClient(), client.getCodeClient());
            } else {
                log.warn("Client non trouvé pour codeClient: {}", codeClient);
            }

            response.put("status", "success");
            log.info("Fin test ClientRepository - Succès");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Erreur critique dans test ClientRepository: {}", e.getMessage(), e);
            response.put("status", "error");
            response.put("error", e.getMessage());
            return ResponseEntity.status(500).body(response);
        }
    }
}