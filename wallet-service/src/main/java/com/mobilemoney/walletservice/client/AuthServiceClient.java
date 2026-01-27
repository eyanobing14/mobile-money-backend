// [file name]: AuthServiceClient.java (NOUVEAU FICHIER)
package com.mobilemoney.walletservice.client;

import com.mobilemoney.walletservice.dto.TokenValidationRequest;
import com.mobilemoney.walletservice.dto.TokenValidationResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "auth-service", path = "/api/auth/v1")
public interface AuthServiceClient {

    @PostMapping("/validate-token")
    @CircuitBreaker(name = "authService", fallbackMethod = "validateTokenFallback")
    ResponseEntity<TokenValidationResponse> validateToken(@RequestBody TokenValidationRequest request);

    default ResponseEntity<TokenValidationResponse> validateTokenFallback(TokenValidationRequest request, Throwable t) {
        return ResponseEntity.status(503).body(new TokenValidationResponse(
                false, null, null, null, null, null, "Service indisponible", java.time.LocalDateTime.now()
        ));
    }
}