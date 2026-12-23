// [file name]: FeeConfigurationController.java
package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.config.CustomUserDetails;
import com.mobilemoney.walletservice.entity.FeeConfiguration;
import com.mobilemoney.walletservice.service.FeeCalculationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/fee-configurations")
@RequiredArgsConstructor
@Tag(name = "Configuration des Frais", description = "API pour la gestion dynamique des frais (super_admin uniquement)")
public class FeeConfigurationController {

    private final FeeCalculationService feeCalculationService;

    @GetMapping
    @Operation(summary = "Lister toutes les configurations de frais")
    public ResponseEntity<List<FeeConfiguration>> getAllFeeConfigurations(
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);
        List<FeeConfiguration> configurations = feeCalculationService.getAllFeeConfigurations();
        return ResponseEntity.ok(configurations);
    }

    @GetMapping("/{idFrais}")
    @Operation(summary = "Obtenir une configuration de frais par ID")
    public ResponseEntity<FeeConfiguration> getFeeConfigurationById(
            @PathVariable Long idFrais,
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);
        FeeConfiguration configuration = feeCalculationService.getFeeConfigurationById(idFrais);
        return ResponseEntity.ok(configuration);
    }

    @PutMapping("/{idFrais}")
    @Operation(summary = "Modifier une configuration de frais")
    public ResponseEntity<FeeConfiguration> updateFeeConfiguration(
            @PathVariable Long idFrais,
            @RequestBody FeeConfiguration updatedConfig,
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);
        FeeConfiguration configuration = feeCalculationService.updateFeeConfiguration(idFrais, updatedConfig);
        return ResponseEntity.ok(configuration);
    }

    @PostMapping("/{typeFrais}/adjust")
    @Operation(summary = "Ajuster manuellement les frais")
    public ResponseEntity<Map<String, Object>> manuallyAdjustFees(
            @PathVariable String typeFrais,
            @RequestParam BigDecimal dailyVolume,
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateSuperAdminRole(adminDetails);
        feeCalculationService.adjustFeesBasedOnVolume(typeFrais, dailyVolume);

        return ResponseEntity.ok(Map.of(
                "message", "Frais ajustés avec succès",
                "type_frais", typeFrais,
                "volume_utilise", dailyVolume
        ));
    }

    private void validateSuperAdminRole(CustomUserDetails userDetails) {
        if (userDetails == null || !"super_admin".equals(userDetails.getRole())) {
            throw new AccessDeniedException("Accès réservé aux super administrateurs");
        }
    }

    // Exception
    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }
}