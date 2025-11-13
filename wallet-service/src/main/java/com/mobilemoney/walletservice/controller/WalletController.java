// [file name]: WalletController.java
package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.config.CustomUserDetails;
import com.mobilemoney.walletservice.dto.WalletResponse;
import com.mobilemoney.walletservice.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/wallets")
@RequiredArgsConstructor
@Tag(name = "Gestion des Portefeuilles", description = "API pour la consultation des portefeuilles et soldes")
public class WalletController {

    private final WalletService walletService;

    @GetMapping("/me")
    @Operation(summary = "Récupérer mon portefeuille",
            description = "Retourne le solde et les métadonnées du portefeuille avec statistiques")
    public ResponseEntity<WalletResponse> getMyWallet(@AuthenticationPrincipal CustomUserDetails userDetails) {
        WalletResponse wallet = walletService.getMyWallet(userDetails.getUserId());
        return ResponseEntity.ok(wallet);
    }

    @GetMapping("/me/balance")
    @Operation(summary = "Récupérer uniquement le solde",
            description = "Endpoint optimisé pour affichage rapide du solde")
    public ResponseEntity<Map<String, BigDecimal>> getMyBalance(@AuthenticationPrincipal CustomUserDetails userDetails) {
        BigDecimal balance = walletService.getMyBalance(userDetails.getUserId());
        return ResponseEntity.ok(Map.of("solde", balance));
    }

    // Gestion des exceptions
    @ExceptionHandler(WalletService.WalletNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleWalletNotFound(WalletService.WalletNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(Map.of("error", "wallet_not_found", "message", ex.getMessage()));
    }

    @ExceptionHandler(WalletService.InsufficientBalanceException.class)
    public ResponseEntity<Map<String, String>> handleInsufficientBalance(WalletService.InsufficientBalanceException ex) {
        return ResponseEntity.status(400)
                .body(Map.of("error", "insufficient_balance", "message", ex.getMessage()));
    }
}