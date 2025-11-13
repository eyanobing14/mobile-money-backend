package com.mobilemoney.walletservice.config;

import feign.RequestInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Slf4j
@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor bearerTokenRequestInterceptor() {
        return requestTemplate -> {
            try {
                // Méthode 1: Récupérer depuis le contexte de sécurité
                var authentication = SecurityContextHolder.getContext().getAuthentication();

                log.info("🔐 Feign Interceptor - Authentication type: {}",
                        authentication != null ? authentication.getClass().getSimpleName() : "null");

                if (authentication != null && authentication.getCredentials() instanceof String) {
                    String token = (String) authentication.getCredentials();
                    log.info("🔐 Feign Interceptor - Adding Bearer token from credentials");
                    requestTemplate.header("Authorization", "Bearer " + token);
                }
                // Méthode 2: Récupérer directement depuis la requête HTTP
                else {
                    ServletRequestAttributes attributes = (ServletRequestAttributes)
                            RequestContextHolder.getRequestAttributes();
                    if (attributes != null) {
                        HttpServletRequest request = attributes.getRequest();
                        String authHeader = request.getHeader("Authorization");
                        if (authHeader != null && authHeader.startsWith("Bearer ")) {
                            log.info("🔐 Feign Interceptor - Adding Bearer token from request header");
                            requestTemplate.header("Authorization", authHeader);
                        } else {
                            log.warn("⚠️ Feign Interceptor - No Authorization header found in request");
                        }
                    } else {
                        log.warn("⚠️ Feign Interceptor - No request context available");
                    }
                }
            } catch (Exception e) {
                log.error("❌ Feign Interceptor - Error: {}", e.getMessage());
            }
        };
    }
}