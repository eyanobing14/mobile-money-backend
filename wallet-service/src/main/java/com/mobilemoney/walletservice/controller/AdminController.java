// [file name]: AdminController.java
package com.mobilemoney.walletservice.controller;

import com.mobilemoney.walletservice.config.CustomUserDetails;
import com.mobilemoney.walletservice.dto.*;
import com.mobilemoney.walletservice.service.AdminService;
import com.mobilemoney.walletservice.service.ExportService;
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
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@Tag(name = "Administration", description = "API d'administration pour la gestion des transactions et commissions")
public class AdminController {

    private final AdminService adminService;
    private final ExportService exportService;

    @GetMapping("/transactions")
    @Operation(summary = "Liste complète des transactions",
            description = "Recherche avancée avec export CSV (admin/super_admin uniquement)")
    public ResponseEntity<TransactionListResponse> getAllTransactions(
            @AuthenticationPrincipal CustomUserDetails adminDetails,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long agentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(defaultValue = "json") String export) {

        validateAdminRole(adminDetails);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by("date").descending());

        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        TransactionListResponse response = adminService.getAllTransactionsWithFilters(
                type, status, agentId, startDateTime, endDateTime, minAmount, maxAmount, pageable);

        if ("csv".equalsIgnoreCase(export)) {
            // return exportToCSV(response);
        }

        return ResponseEntity.ok(response);
    }

    @GetMapping("/agents/{idAgent}/commissions")
    @Operation(summary = "Commissions d'un agent",
            description = "Détail des commissions avec pagination, filtres et export CSV")
    public ResponseEntity<AgentCommissionResponse> getAgentCommissions(
            @PathVariable Long idAgent,
            @AuthenticationPrincipal CustomUserDetails adminDetails,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Boolean paidOnly,
            @RequestParam(defaultValue = "json") String export) {

        validateAdminRole(adminDetails);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by("dateAttribution").descending());

        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        AgentCommissionResponse response = adminService.getAgentCommissions(
                idAgent, startDateTime, endDateTime, paidOnly, pageable);

        if ("csv".equalsIgnoreCase(export)) {
            // return exportCommissionsToCSV(response);
        }

        return ResponseEntity.ok(response);
    }

    @PostMapping("/agents/{idAgent}/commissions/pay")
    @Operation(summary = "Payer les commissions d'un agent",
            description = "Marque toutes les commissions en attente comme payées")
    public ResponseEntity<Map<String, Object>> payAgentCommissions(
            @PathVariable Long idAgent,
            @AuthenticationPrincipal CustomUserDetails adminDetails) {

        validateAdminRole(adminDetails);

        Map<String, Object> result = adminService.payAllPendingCommissions(idAgent);
        return ResponseEntity.ok(result);
    }

    // MÉTHODES UTILITAIRES
    private void validateAdminRole(CustomUserDetails userDetails) {
        String role = userDetails.getRole();
        System.out.println("🔍 Rôle utilisateur: " + role);
        System.out.println("🔍 Autorités: " + userDetails.getAuthorities());
        
        if (!"admin".equalsIgnoreCase(role) && !"super_admin".equalsIgnoreCase(role) && 
            !"ADMIN".equals(role) && !"SUPER_ADMIN".equals(role)) {
            System.out.println("❌ Accès refusé pour le rôle: " + role);
            throw new AccessDeniedException("Accès réservé aux administrateurs. Rôle actuel: " + role);
        }
        System.out.println("✅ Accès admin autorisé pour le rôle: " + role);
    }

    // [file name]: AdminController.java (AJOUTS)
// Ajouter ces méthodes au AdminController existant

    @GetMapping(value = "/transactions/export", produces = "text/csv")
    @Operation(summary = "Export CSV des transactions")
    public ResponseEntity<String> exportTransactionsCSV(
            @AuthenticationPrincipal CustomUserDetails adminDetails,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long agentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount) {

        validateAdminRole(adminDetails);

        // Récupérer toutes les transactions sans pagination
        Pageable pageable = Pageable.unpaged();
        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        TransactionListResponse response = adminService.getAllTransactionsWithFilters(
                type, status, agentId, startDateTime, endDateTime, minAmount, maxAmount, pageable);

        String csvContent = exportService.exportTransactionsToCSV(response.data());

        return ResponseEntity.ok()
                .header("Content-Type", "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=transactions_" +
                        java.time.LocalDate.now() + ".csv")
                .body(csvContent);
    }

    @GetMapping(value = "/agents/{idAgent}/commissions/export", produces = "text/csv")
    @Operation(summary = "Export CSV des commissions d'un agent")
    public ResponseEntity<String> exportAgentCommissionsCSV(
            @PathVariable Long idAgent,
            @AuthenticationPrincipal CustomUserDetails adminDetails,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Boolean paidOnly) {

        validateAdminRole(adminDetails);

        Pageable pageable = Pageable.unpaged();
        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        AgentCommissionResponse response = adminService.getAgentCommissions(
                idAgent, startDateTime, endDateTime, paidOnly, pageable);

        String csvContent = exportService.exportCommissionsToCSV(response);

        return ResponseEntity.ok()
                .header("Content-Type", "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=commissions_agent_" +
                        idAgent + "_" + java.time.LocalDate.now() + ".csv")
                .body(csvContent);
    }

    // AJOUTER cet endpoint
    @GetMapping("/dashboard/stats")
    public ResponseEntity<Map<String, Object>> getDashboardStats(
            @AuthenticationPrincipal CustomUserDetails adminDetails,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        validateAdminRole(adminDetails);

        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        Map<String, Object> stats = adminService.getDashboardStats(startDateTime, endDateTime);
        return ResponseEntity.ok(stats);
    }

    // Exception
    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }

    // Gestion des exceptions
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(403)
                .body(Map.of("error", "access_denied", "message", ex.getMessage()));
    }

    @ExceptionHandler(AdminService.AgentNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleAgentNotFound(AdminService.AgentNotFoundException ex) {
        return ResponseEntity.status(404)
                .body(Map.of("error", "agent_not_found", "message", ex.getMessage()));
    }
}