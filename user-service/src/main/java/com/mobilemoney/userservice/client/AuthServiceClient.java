package com.mobilemoney.userservice.client;

import com.mobilemoney.userservice.dto.TokenValidationRequest;
import com.mobilemoney.userservice.dto.TokenValidationResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "auth-service",
        path = "/api/auth/v1",
        fallback = AuthServiceClientFallback.class
)
public interface AuthServiceClient {

    @PostMapping("/validate-token")
    @CircuitBreaker(name = "authService", fallbackMethod = "validateTokenFallback")
    ResponseEntity<TokenValidationResponse> validateToken(@RequestBody TokenValidationRequest request);

    // MÉTHODE FALLBACK
    default ResponseEntity<TokenValidationResponse> validateTokenFallback(TokenValidationRequest request, Throwable t) {
        return ResponseEntity.ok(new TokenValidationResponse(
                false,
                null,
                null,
                null,
                null,
                null,
                "Service d'authentification indisponible (Circuit Breaker)",
                java.time.LocalDateTime.now()
        ));
    }
}