package com.mobilemoney.userservice.controller;

import com.mobilemoney.userservice.config.CustomUserDetails;
import com.mobilemoney.userservice.dto.*;
import com.mobilemoney.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "User Service", description = "API de gestion des utilisateurs")
public class UserController {

    private final UserService userService;

    // === ENDPOINTS EXISTANTS ===

    @GetMapping("/me")
    @Operation(summary = "Récupérer mon profil")
    public ResponseEntity<UserProfileResponse> getMyProfile(@AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("🔍 Récupération profil utilisateur ID: {}", userDetails.getUserId());
        return ResponseEntity.ok(userService.getMyProfile(userDetails.getUserId()));
    }

    // CORRECTION : Ajouter le nom du path variable explicitement
    @GetMapping("/admin/users")
    @Operation(summary = "Lister les utilisateurs (admin uniquement)")
    public ResponseEntity<UserListResponse> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @AuthenticationPrincipal CustomUserDetails requesterDetails) {
        log.info("🔍 Admin {} liste les utilisateurs - page: {}, size: {}, search: {}, status: {}, sort: {}",
                requesterDetails.getUsername(), page, size, search, status, sort);
        return ResponseEntity.ok(userService.getUserList(search, status, page, size, sort, requesterDetails.getUserId()));
    }

    @GetMapping("/users/{userId}")
    @Operation(summary = "Récupérer un utilisateur (admin uniquement)")
    public ResponseEntity<UserProfileResponse> getUserById(
            @PathVariable("userId") Long userId,
            @AuthenticationPrincipal CustomUserDetails requesterDetails) {
        log.info("🔍 Admin {} recherche utilisateur ID: {}", requesterDetails.getUsername(), userId);
        return ResponseEntity.ok(userService.getUserById(userId, requesterDetails.getUserId()));
    }

    @PatchMapping("/me")
    @Operation(summary = "Mettre à jour mon profil")
    public ResponseEntity<UserProfileResponse> updateMyProfile(
            @RequestBody @Valid UpdateProfileRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("✏️ Mise à jour profil utilisateur ID: {}", userDetails.getUserId());
        return ResponseEntity.ok(userService.updateMyProfile(userDetails.getUserId(), request));
    }

    // CORRECTION : Ajouter le nom du path variable
    @PatchMapping("/users/{userId}/status")
    @Operation(summary = "Modifier le statut d'un utilisateur (admin)")
    public ResponseEntity<Map<String, Object>> updateUserStatus(
            @PathVariable("userId") Long userId, // ← CORRECTION ICI
            @RequestBody @Valid UpdateUserStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails requesterDetails) {
        log.info("⚙️ Admin {} modifie statut utilisateur ID: {}", requesterDetails.getUsername(), userId);
        return ResponseEntity.ok(userService.updateUserStatus(
                userId, request.isActive(), requesterDetails.getUserId()));
    }

    // === NOUVEAUX ENDPOINTS ===

    // CORRECTION : Ajouter le nom du path variable
    @PatchMapping("/agents/{agentId}/status")
    @Operation(summary = "Modifier le statut d'un agent (admin)")
    public ResponseEntity<Map<String, Object>> updateAgentStatus(
            @PathVariable("agentId") Long agentId, // ← CORRECTION ICI
            @RequestBody @Valid UpdateAgentStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails requesterDetails) {
        log.info("⚙️ Admin {} modifie statut agent ID: {}", requesterDetails.getUsername(), agentId);
        return ResponseEntity.ok(userService.updateAgentStatus(
                agentId, request.status(), requesterDetails.getUserId()));
    }

    // CORRECTION : Ajouter les noms des path variables
    @GetMapping("/roles/{roleType}/code/{code}")
    @Operation(summary = "Récupérer infos par code rôle (authentification requise)")
    public ResponseEntity<RoleInfoResponse> getRoleInfoByCode(
            @PathVariable("roleType") String roleType,
            @PathVariable("code") String code,
            @AuthenticationPrincipal CustomUserDetails userDetails) { // ← AJOUT de l'authentification

        log.info("🔍 Utilisateur {} recherche info rôle: type={}, code={}",
                userDetails.getUsername(), roleType, code);

        return ResponseEntity.ok(userService.getRoleInfoByCode(code, roleType, userDetails.getUserId()));
    }
    // Dans UserController.java
    @GetMapping("/clients/code/{code}")
    public ResponseEntity<RoleInfoResponse> getClientInfoByCode(
            @PathVariable("code") String code,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(userService.getRoleInfoByCode(code, "client", userDetails.getUserId()));
    }

    @GetMapping("/public/users/{userId}")
    @Operation(summary = "Récupérer un utilisateur (public pour services internes)")
    public ResponseEntity<UserProfileResponse> getUserByIdPublic(@PathVariable("userId") Long userId) {
        log.info("🔍 Appel public pour utilisateur ID: {}", userId);
        return ResponseEntity.ok(userService.getUserByIdInternal(userId));
    }

    //
    @PostMapping("/public/users/{userId}/validate-pin")
    @Operation(summary = "Valider le PIN d'un utilisateur")
    public ResponseEntity<Map<String, Object>> validateUserPIN(
            @PathVariable("userId") Long userId,
            @RequestBody Map<String, String> request) {

        log.info("🔐 Validation PIN pour l'utilisateur: {}", userId);

        String pin = request.get("pin");
        boolean isValid = userService.validateUserPIN(userId, pin);

        return ResponseEntity.ok(Map.of(
                "user_id", userId,
                "pin_valid", isValid,
                "message", isValid ? "PIN valide" : "PIN invalide"
        ));
    }

    // === GESTION DES EXCEPTIONS ===

    @ExceptionHandler(UserService.UserNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUserNotFound(UserService.UserNotFoundException ex) {
        log.warn("❌ Utilisateur non trouvé: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("user_not_found", ex.getMessage()));
    }

    @ExceptionHandler(UserService.RoleInfoNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleRoleInfoNotFound(UserService.RoleInfoNotFoundException ex) {
        log.warn("❌ Info rôle non trouvée: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("role_info_not_found", ex.getMessage()));
    }

    @ExceptionHandler(UserService.ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(UserService.ConflictException ex) {
        log.warn("⚠️ Conflit: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("conflict", ex.getMessage()));
    }

    @ExceptionHandler(UserService.AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(UserService.AccessDeniedException ex) {
        log.warn("🚫 Accès refusé: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ErrorResponse("access_denied", ex.getMessage()));
    }

    // Health check
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> health = Map.of(
                "status", "UP",
                "service", "user-service",
                "timestamp", java.time.LocalDateTime.now()
        );
        return ResponseEntity.ok(health);
    }
}