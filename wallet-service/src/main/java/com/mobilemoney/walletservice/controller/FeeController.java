// [file name]: FeeController.java
package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.config.CustomUserDetails;
import com.mobilemoney.walletservice.dto.FeeCalculationResponse;
import com.mobilemoney.walletservice.service.FeeCalculationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/fees")
@RequiredArgsConstructor
@Tag(name = "Calcul des Frais", description = "API pour la simulation des frais de transaction (super_admin uniquement)")
public class FeeController {

    private final FeeCalculationService feeCalculationService;

    @PostMapping("/calculate")
    @Operation(summary = "Simuler les frais",
            description = "Endpoint pour simulation des frais selon le type de transaction (super_admin uniquement)")
    public ResponseEntity<FeeCalculationResponse> calculateFees(
            @RequestBody FeeCalculationRequest request,
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);

        FeeCalculationResponse response = feeCalculationService.calculateFees(
                request.typeFrais(), request.montant());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/universal")
    @Operation(summary = "Obtenir les pourcentages de frais universels")
    public ResponseEntity<Map<String, BigDecimal>> getUniversalFees(
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);
        Map<String, BigDecimal> universalFees = feeCalculationService.getUniversalFeePercentages();
        return ResponseEntity.ok(universalFees);
    }

    @PutMapping("/universal/{feeKey}")
    @Operation(summary = "Mettre à jour un pourcentage de frais universel")
    public ResponseEntity<Map<String, String>> updateUniversalFee(
            @PathVariable String feeKey,
            @RequestParam BigDecimal percentage,
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);
        feeCalculationService.updateUniversalFeePercentage(feeKey, percentage);

        return ResponseEntity.ok(Map.of(
                "message", "Pourcentage de frais mis à jour avec succès",
                "fee_key", feeKey,
                "new_percentage", percentage.toString() + "%"
        ));
    }

    // Record pour la requête
    public record FeeCalculationRequest(
            @NotNull(message = "Le type de frais est obligatoire")
            String typeFrais,

            @NotNull(message = "Le montant est obligatoire")
            @DecimalMin(value = "0.01", message = "Le montant doit être positif")
            BigDecimal montant
    ) {}

    private void validateSuperAdminRole(CustomUserDetails userDetails) {
        if (userDetails == null || !"super_admin".equals(userDetails.getRole())) {
            throw new AccessDeniedException("Accès réservé aux super administrateurs");
        }
    }

    // Gestion des exceptions
    @ExceptionHandler(FeeCalculationService.FeeConfigurationNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleFeeConfigNotFound(
            FeeCalculationService.FeeConfigurationNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(Map.of("error", "fee_config_not_found", "message", ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(403)
                .body(Map.of("error", "access_denied", "message", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(400)
                .body(Map.of("error", "invalid_argument", "message", ex.getMessage()));
    }

    // Exception
    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }
}