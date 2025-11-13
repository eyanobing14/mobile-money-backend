// [file name]: UniversalTransactionController.java
package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.config.CustomUserDetails;
import com.mobilemoney.walletservice.dto.*;
import com.mobilemoney.walletservice.service.UniversalTransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
@Tag(name = "Transactions Universelles", description = "API unifiée pour tous les types de transactions")
public class UniversalTransactionController {

    private final UniversalTransactionService transactionService;

    @PostMapping("/validate-receiver")
    @Operation(summary = "Valider un receiver et calculer les frais")
    public ResponseEntity<TransactionValidationResponse> validateReceiver(
            @Valid @RequestBody TransactionValidationRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        TransactionValidationResponse response = transactionService.validateReceiver(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/transfer")
    @Operation(summary = "Transfert universel",
            description = "Transfert entre utilisateurs de même type (Client→Client, Agent→Agent, Marchand→Marchand)")
    public ResponseEntity<TransactionResponse> universalTransfer(
            @Valid @RequestBody UniversalTransferRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        TransactionResponse response = transactionService.processUniversalTransfer(request, userDetails.getUserId());
        return ResponseEntity.status(201).body(response);
    }

    @PostMapping("/deposit")
    @Operation(summary = "Dépôt (Cash-In)",
            description = "Dépôt d'argent par un agent vers un client")
    public ResponseEntity<TransactionResponse> deposit(
            @Valid @RequestBody UniversalTransferRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        validateAgentRole(userDetails);
        TransactionResponse response = transactionService.processDeposit(request, userDetails.getUserId());
        return ResponseEntity.status(201).body(response);
    }

    @PostMapping("/withdrawal")
    @Operation(summary = "Retrait (Cash-Out)",
            description = "Retrait d'argent par un client vers un agent")
    public ResponseEntity<TransactionResponse> withdrawal(
            @Valid @RequestBody UniversalTransferRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        TransactionResponse response = transactionService.processWithdrawal(request, userDetails.getUserId());
        return ResponseEntity.status(201).body(response);
    }

    @PostMapping("/payment")
    @Operation(summary = "Paiement marchand",
            description = "Paiement d'un client ou agent vers un marchand")
    public ResponseEntity<TransactionResponse> payment(
            @Valid @RequestBody UniversalTransferRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        // Le paiement utilise le transfert universel avec validation spécifique
        TransactionResponse response = transactionService.processUniversalTransfer(request, userDetails.getUserId());
        return ResponseEntity.status(201).body(response);
    }

    private void validateAgentRole(CustomUserDetails userDetails) {
        if (!"agent".equals(userDetails.getRole())) {
            throw new AccessDeniedException("Accès réservé aux agents");
        }
    }

    // GESTION DES EXCEPTIONS
    @ExceptionHandler(UniversalTransactionService.ReceiverNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleReceiverNotFound(UniversalTransactionService.ReceiverNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(Map.of("error", "receiver_not_found", "message", ex.getMessage()));
    }

    @ExceptionHandler(UniversalTransactionService.InvalidTransactionException.class)
    public ResponseEntity<Map<String, String>> handleInvalidTransaction(UniversalTransactionService.InvalidTransactionException ex) {
        return ResponseEntity.status(400)
                .body(Map.of("error", "invalid_transaction", "message", ex.getMessage()));
    }

    @ExceptionHandler(UniversalTransactionService.InvalidPINException.class)
    public ResponseEntity<Map<String, String>> handleInvalidPIN(UniversalTransactionService.InvalidPINException ex) {
        return ResponseEntity.status(400)
                .body(Map.of("error", "invalid_pin", "message", ex.getMessage()));
    }

    @ExceptionHandler(UniversalTransactionService.InsufficientBalanceException.class)
    public ResponseEntity<Map<String, String>> handleInsufficientBalance(UniversalTransactionService.InsufficientBalanceException ex) {
        return ResponseEntity.status(400)
                .body(Map.of("error", "insufficient_balance", "message", ex.getMessage()));
    }

    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }
}