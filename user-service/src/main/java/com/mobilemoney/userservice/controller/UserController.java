package com.mobilemoney.userservice.controller;

import com.mobilemoney.userservice.config.CustomUserDetails;
import com.mobilemoney.userservice.dto.*;
import com.mobilemoney.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "User Service", description = "API de gestion des profils utilisateurs")
public class UserController {

    private final UserService userService;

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

    // Gestion des exceptions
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
}