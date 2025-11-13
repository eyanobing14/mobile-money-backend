// [file name]: FeeController.java
package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.dto.FeeCalculationResponse;
import com.mobilemoney.walletservice.service.FeeCalculationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/fees")
@RequiredArgsConstructor
@Tag(name = "Calcul des Frais", description = "API pour la simulation des frais de transaction")
public class FeeController {

    private final FeeCalculationService feeCalculationService;

    @PostMapping("/calculate")
    @Operation(summary = "Simuler les frais",
            description = "Endpoint public pour simulation des frais selon le type de transaction")
    public ResponseEntity<FeeCalculationResponse> calculateFees(
            @RequestBody FeeCalculationRequest request) {

        FeeCalculationResponse response = feeCalculationService.calculateFees(
                request.typeFrais(), request.montant());

        return ResponseEntity.ok(response);
    }

    // Record pour la requête
    public record FeeCalculationRequest(
            @NotNull(message = "Le type de frais est obligatoire")
            String typeFrais,

            @NotNull(message = "Le montant est obligatoire")
            @DecimalMin(value = "0.01", message = "Le montant doit être positif")
            BigDecimal montant
    ) {}

    // Gestion des exceptions
    @ExceptionHandler(FeeCalculationService.FeeConfigurationNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleFeeConfigNotFound(
            FeeCalculationService.FeeConfigurationNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(Map.of("error", "fee_config_not_found", "message", ex.getMessage()));
    }
}