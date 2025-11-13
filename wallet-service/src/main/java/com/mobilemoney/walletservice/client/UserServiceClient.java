// [file name]: UserServiceClient.java - CORRIGÉ
package com.mobilemoney.walletservice.client;

import com.mobilemoney.walletservice.dto.*;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "user-service", path = "/api/v1")
public interface UserServiceClient {

    // ✅ NOUVELLES MÉTHODES : Recherche par codes spécifiques
    @GetMapping("/clients/code/{codeClient}")
//    @CircuitBreaker(name = "userService", fallbackMethod = "getClientByCodeFallback")
    ResponseEntity<UserProfileResponse> getClientByCode(@PathVariable("codeClient") String codeClient);

    @GetMapping("/agents/code/{codeAgent}")
    @CircuitBreaker(name = "userService", fallbackMethod = "getAgentByCodeFallback")
    ResponseEntity<UserProfileResponse> getAgentByCode(@PathVariable("codeAgent") String codeAgent);

    @GetMapping("/marchands/code/{codeMarchand}")
    @CircuitBreaker(name = "userService", fallbackMethod = "getMarchandByCodeFallback")
    ResponseEntity<UserProfileResponse> getMarchandByCode(@PathVariable("codeMarchand") String codeMarchand);

    // Méthodes existantes
    @GetMapping("/users/{idUser}")
    @CircuitBreaker(name = "userService", fallbackMethod = "getUserByIdFallback")
    ResponseEntity<UserProfileResponse> getUserById(@PathVariable("idUser") Long idUser);

    // Fallback methods
    default ResponseEntity<UserProfileResponse> getClientByCodeFallback(String codeClient, Throwable t) {
        return ResponseEntity.status(503).body(createFallbackUserProfile("client"));
    }

    default ResponseEntity<UserProfileResponse> getAgentByCodeFallback(String codeAgent, Throwable t) {
        return ResponseEntity.status(503).body(createFallbackUserProfile("agent"));
    }

    default ResponseEntity<UserProfileResponse> getMarchandByCodeFallback(String codeMarchand, Throwable t) {
        return ResponseEntity.status(503).body(createFallbackUserProfile("marchand"));
    }

    default ResponseEntity<UserProfileResponse> getUserByIdFallback(Long idUser, Throwable t) {
        return ResponseEntity.status(503).body(createFallbackUserProfile("client"));
    }

    private UserProfileResponse createFallbackUserProfile(String role) {
        return new UserProfileResponse(
                0L, "N/A", "Utilisateur", "N/A", role, true,
                java.time.LocalDateTime.now(), java.time.LocalDateTime.now(),
                null, null, null, null, null
        );
    }
}