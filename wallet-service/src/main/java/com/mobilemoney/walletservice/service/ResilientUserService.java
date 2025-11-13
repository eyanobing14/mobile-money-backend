package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.client.AuthServiceClient;
import com.mobilemoney.walletservice.client.UserServiceClient;
import com.mobilemoney.walletservice.dto.TokenValidationRequest;
import com.mobilemoney.walletservice.dto.TokenValidationResponse;
import com.mobilemoney.walletservice.dto.UserProfileResponse;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResilientUserService {

    private final UserServiceClient userServiceClient;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;
    private final AuthServiceClient authServiceClient;

    private static final String USER_SERVICE_CB = "userService";
    private static final String USER_SERVICE_RETRY = "userServiceRetry";

    public TokenValidationResponse validateTokenWithResilience(String token) {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(USER_SERVICE_CB);
        Retry retry = retryRegistry.retry(USER_SERVICE_RETRY);

        Supplier<ResponseEntity<TokenValidationResponse>> supplier =
                () -> authServiceClient.validateToken(new TokenValidationRequest(token));

        Supplier<ResponseEntity<TokenValidationResponse>> decoratedSupplier =
                CircuitBreaker.decorateSupplier(circuitBreaker,
                        Retry.decorateSupplier(retry, supplier));

        try {
            ResponseEntity<TokenValidationResponse> response = decoratedSupplier.get();
            logCircuitBreakerStatus(circuitBreaker);
            return response.getBody();
        } catch (Exception e) {
            log.error("❌ Échec validation token après retry: {}", e.getMessage());
            logCircuitBreakerStatus(circuitBreaker);
            return createFallbackTokenResponse();
        }
    }

    public UserProfileResponse getUserProfileWithResilience(Long userId) {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(USER_SERVICE_CB);
        Retry retry = retryRegistry.retry(USER_SERVICE_RETRY);

        Supplier<ResponseEntity<UserProfileResponse>> supplier =
                () -> userServiceClient.getUserById(userId);

        Supplier<ResponseEntity<UserProfileResponse>> decoratedSupplier =
                CircuitBreaker.decorateSupplier(circuitBreaker,
                        Retry.decorateSupplier(retry, supplier));

        try {
            ResponseEntity<UserProfileResponse> response = decoratedSupplier.get();
            logCircuitBreakerStatus(circuitBreaker);
            return response.getBody();
        } catch (Exception e) {
            log.error("❌ Échec récupération profil user {} après retry: {}", userId, e.getMessage());
            logCircuitBreakerStatus(circuitBreaker);
            return createFallbackUserProfile(userId);
        }
    }

    // CORRECTION: Méthode pour récupérer l'état du circuit breaker
    public CircuitBreaker.State getCircuitBreakerState() {
        return circuitBreakerRegistry.circuitBreaker(USER_SERVICE_CB).getState();
    }

    public void resetCircuitBreaker() {
        circuitBreakerRegistry.circuitBreaker(USER_SERVICE_CB).reset();
        log.info("🔄 Circuit Breaker reset");
    }

    private TokenValidationResponse createFallbackTokenResponse() {
        return new TokenValidationResponse(
                false, null, null, null, null, null,
                "Service d'authentification temporairement indisponible",
                java.time.LocalDateTime.now()
        );
    }

    private UserProfileResponse createFallbackUserProfile(Long userId) {
        return new UserProfileResponse(
                userId, "N/A", "Utilisateur", "N/A", "client", true,
                java.time.LocalDateTime.now(), java.time.LocalDateTime.now(),
                null, null, null, null, null
        );
    }

    private void logCircuitBreakerStatus(CircuitBreaker circuitBreaker) {
        CircuitBreaker.Metrics metrics = circuitBreaker.getMetrics();
        log.debug("🔌 Circuit Breaker Status: {} - Failure Rate: {}%",
                circuitBreaker.getState(),
                metrics.getFailureRate());
    }
}