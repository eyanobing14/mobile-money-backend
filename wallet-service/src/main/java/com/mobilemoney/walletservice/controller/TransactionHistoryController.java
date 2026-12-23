package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.config.CustomUserDetails;
import com.mobilemoney.walletservice.dto.TransactionListResponse;
import com.mobilemoney.walletservice.dto.TransactionResponse;
import com.mobilemoney.walletservice.service.TransactionHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
@Tag(name = "Historique des Transactions", description = "API pour consulter l'historique des transactions")
public class TransactionHistoryController {

    private final TransactionHistoryService historyService;

    @GetMapping("/history")
    @Operation(summary = "Historique de mes transactions")
    public ResponseEntity<TransactionListResponse> getMyTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount) {

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by("date").descending());
        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        TransactionListResponse response;
        
        // Si l'utilisateur est admin, récupérer toutes les transactions
        String role = userDetails.getRole();
        if ("admin".equalsIgnoreCase(role) || "ADMIN".equals(role)) {
            response = historyService.getAllTransactions(
                    type, status, startDateTime, endDateTime, minAmount, maxAmount, pageable);
        } else {
            response = historyService.getUserTransactions(
                    userDetails.getUserId(), type, status, startDateTime, endDateTime,
                    minAmount, maxAmount, pageable);
        }

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Détail d'une transaction")
    public ResponseEntity<TransactionResponse> getTransactionDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        TransactionResponse response = historyService.getTransactionDetail(id, userDetails.getUserId());
        return ResponseEntity.ok(response);
    }
}