// [file name]: RateLimitFilter.java
package com.mobilemoney.walletservice.config;

import com.mobilemoney.walletservice.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String clientIp = getClientIp(request);
        String requestUri = request.getRequestURI();

        // Appliquer le rate limiting seulement sur les endpoints critiques
        if (isCriticalEndpoint(requestUri)) {
            RateLimitService.RateLimitType type = getRateLimitType(requestUri);

            if (rateLimitService.isRateLimited(clientIp, type)) {
                log.warn("🚫 Rate limit exceeded for IP: {} on endpoint: {}", clientIp, requestUri);
                sendRateLimitResponse(response);
                return;
            }

            // Enregistrer la requête
            rateLimitService.recordRequest(clientIp, type);
        }

        filterChain.doFilter(request, response);
    }

    private boolean isCriticalEndpoint(String requestUri) {
        return requestUri.contains("/transactions/") ||
                requestUri.contains("/wallets/me/balance");
    }

    private RateLimitService.RateLimitType getRateLimitType(String requestUri) {
        if (requestUri.contains("/transactions/cash-in") ||
                requestUri.contains("/transactions/cash-out") ||
                requestUri.contains("/transactions/transfer") ||
                requestUri.contains("/transactions/payment")) {
            return RateLimitService.RateLimitType.TRANSACTION;
        }
        return RateLimitService.RateLimitType.API_CALL;
    }

    private String getClientIp(HttpServletRequest request) {
        String xfHeader = request.getHeader("X-Forwarded-For");
        if (xfHeader != null) {
            return xfHeader.split(",")[0];
        }
        return request.getRemoteAddr();
    }

    private void sendRateLimitResponse(HttpServletResponse response) throws IOException {
        response.setStatus(429); // Too Many Requests
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"error\": \"rate_limit_exceeded\", " +
                        "\"message\": \"Trop de requêtes. Veuillez réessayer plus tard.\"}"
        );
    }
}