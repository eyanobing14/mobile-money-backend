// [file name]: ResilienceConfig.java
package com.mobilemoney.walletservice.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class ResilienceConfig {

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(50) // 50% de failures déclenche le circuit breaker
                .slowCallRateThreshold(50) // 50% d'appels lents
                .slowCallDurationThreshold(Duration.ofSeconds(2)) // 2 secondes = appel lent
                .waitDurationInOpenState(Duration.ofSeconds(30)) // 30 secondes en état ouvert
                .permittedNumberOfCallsInHalfOpenState(5) // 5 appels en demi-ouvert
                .minimumNumberOfCalls(10) // Au moins 10 appels avant calcul
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(20) // Derniers 20 appels
                .build();

        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    public RetryRegistry retryRegistry() {
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(3) // 3 tentatives maximum
                .waitDuration(Duration.ofMillis(500)) // 500ms entre les tentatives
                .retryOnException(throwable -> !(throwable instanceof IllegalArgumentException))
                .build();

        return RetryRegistry.of(config);
    }
}