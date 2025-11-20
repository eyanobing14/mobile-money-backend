
package com.mobilemoney.walletservice.client;


import com.mobilemoney.walletservice.dto.*;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "user-service", path = "/api/v1")
public interface UserServiceClient {

    // ✅ CORRECTION : Utiliser l'endpoint unique existant
    @GetMapping("/roles/{roleType}/code/{code}")
    @CircuitBreaker(name = "userService", fallbackMethod = "getRoleInfoByCodeFallback")
    ResponseEntity<RoleInfoResponse> getRoleInfoByCode(
            @PathVariable("roleType") String roleType,
            @PathVariable("code") String code);

    // Méthodes existantes
    @GetMapping("/users/{idUser}")
    @CircuitBreaker(name = "userService", fallbackMethod = "getUserByIdFallback")
    ResponseEntity<UserProfileResponse> getUserById(@PathVariable("idUser") Long idUser);

    @GetMapping("/public/users/{userId}")
    ResponseEntity<UserProfileResponse> getUserByIdPublic(@PathVariable("userId") Long userId);

    // Fallback methods
    default ResponseEntity<RoleInfoResponse> getRoleInfoByCodeFallback(String roleType, String code, Throwable t) {
        return ResponseEntity.status(503).body(createFallbackRoleInfo(roleType));
    }

    default ResponseEntity<UserProfileResponse> getUserByIdFallback(Long idUser, Throwable t) {
        return ResponseEntity.status(503).body(createFallbackUserProfile("client"));
    }

    private RoleInfoResponse createFallbackRoleInfo(String roleType) {
        return new RoleInfoResponse(
                0L, "N/A", "Utilisateur", roleType, false
        );
    }

    private UserProfileResponse createFallbackUserProfile(String role) {
        return new UserProfileResponse(
                0L, "N/A", "Utilisateur", "N/A", role, true,
                java.time.LocalDateTime.now(), java.time.LocalDateTime.now(),
                null, null, null, null, null
        );
    }
}