// [file name]: ExternalServicesHealthIndicator.java
package com.mobilemoney.walletservice.config;

import com.mobilemoney.walletservice.service.ResilientUserService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ExternalServicesHealthIndicator implements HealthIndicator {

    private final ResilientUserService resilientUserService;

    @Override
    public Health health() {
        try {
            Map<String, Object> details = new HashMap<>();

            // CORRECTION: Récupérer directement l'état du circuit breaker
            CircuitBreaker.State circuitBreakerState = resilientUserService.getCircuitBreakerState();
            details.put("user_service_circuit_breaker", circuitBreakerState.name());

            // CORRECTION: Vérifier la disponibilité basée sur l'état du circuit breaker
            boolean userServiceAvailable = isCircuitBreakerHealthy(circuitBreakerState);
            details.put("user_service_available", userServiceAvailable);

            // Ajouter des métriques supplémentaires
            details.put("timestamp", java.time.LocalDateTime.now());
            details.put("service", "wallet-service");

            if (userServiceAvailable) {
                return Health.up()
                        .withDetails(details)
                        .build();
            } else {
                return Health.down()
                        .withDetails(details)
                        .build();
            }

        } catch (Exception e) {
            return Health.down(e)
                    .withDetail("error", "Erreur lors de la vérification de santé")
                    .build();
        }
    }

    // CORRECTION: Nouvelle méthode pour vérifier la santé du circuit breaker
    private boolean isCircuitBreakerHealthy(CircuitBreaker.State state) {
        return state != CircuitBreaker.State.OPEN && state != CircuitBreaker.State.FORCED_OPEN;
    }

    // CORRECTION: Méthode pour vérifier la connectivité (optionnelle)
    public boolean checkUserServiceConnectivity() {
        try {
            CircuitBreaker.State state = resilientUserService.getCircuitBreakerState();
            return isCircuitBreakerHealthy(state);
        } catch (Exception e) {
            return false;
        }
    }
}