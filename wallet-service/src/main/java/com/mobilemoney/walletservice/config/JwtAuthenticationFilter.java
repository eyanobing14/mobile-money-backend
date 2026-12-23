package com.mobilemoney.walletservice.config;

import com.mobilemoney.walletservice.client.AuthServiceClient;
import com.mobilemoney.walletservice.client.UserServiceClient;
import com.mobilemoney.walletservice.dto.TokenValidationRequest;
import com.mobilemoney.walletservice.dto.TokenValidationResponse;
import feign.FeignException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final AuthServiceClient authServiceClient;
    private final JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        String requestURI = request.getRequestURI();

        // LOGS RÉDUITS - seulement pour le debug
        if (requestURI.contains("/wallets/api/v1/") && !requestURI.contains("/actuator/")) {
            log.debug("🔐 Accès à: {}", requestURI);
        }

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        try {
            // VALIDATION SIMPLIFIÉE SANS LOGS BRUYANTS
            if (!jwtUtil.validateTokenLocally(token)) {
                log.error("🚨 Token invalide pour: {}", requestURI);
                sendErrorResponse(response, "Token invalide");
                return;
            }

            // VALIDATION AVEC AUTH SERVICE
            ResponseEntity<TokenValidationResponse> validationResponse = authServiceClient.validateToken(
                    new TokenValidationRequest(token)
            );

            TokenValidationResponse validation = validationResponse.getBody();

            if (validation == null || !validation.valid() || !Boolean.TRUE.equals(validation.isActive())) {
                log.warn("⚠️ Token rejeté pour: {} - {}", requestURI,
                        validation != null ? validation.message() : "null");
                sendErrorResponse(response, "Token rejeté");
                return;
            }

            // CRÉATION DE L'AUTHENTIFICATION
            String roleAuthority = "ROLE_" + validation.role().toUpperCase();

            CustomUserDetails userDetails = new CustomUserDetails(
                    validation.userId(),
                    validation.username(),
                    validation.role(),
                    validation.email(),
                    Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
            );

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
                    );

            SecurityContextHolder.getContext().setAuthentication(authentication);

            // LOG SUCCÈS SEULEMENT POUR LES ENDPOINTS IMPORTANTS
            if (requestURI.contains("/wallets/api/v1/admin/") || requestURI.contains("/wallets/api/v1/transactions/")) {
                log.info("✅ Accès autorisé: {} - {} - {}", validation.username(), roleAuthority, requestURI);
            }

        } catch (FeignException e) {
            log.error("🚨 Auth Service indisponible: {}", e.getMessage());
            handleDegradedMode(token, response, filterChain, requestURI);
            return;
        } catch (Exception e) {
            log.error("🚨 Erreur authentification: {}", e.getMessage());
            sendErrorResponse(response, "Erreur d'authentification");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void handleDegradedMode(String token, HttpServletResponse response, FilterChain filterChain, String requestURI)
            throws IOException {
        try {
            log.warn("⚠️ Mode dégradé : Utilisation de la validation locale seulement");

            if (jwtUtil.validateTokenLocally(token)) {
                String userId = jwtUtil.getUserIdFromToken(token);
                String username = jwtUtil.getUsernameFromToken(token);
                String role = jwtUtil.getRoleFromToken(token);

                if (userId == null || role == null) {
                    sendErrorResponse(response, "Impossible d'extraire les informations du token");
                    return;
                }

                String roleAuthority = "ROLE_" + role.toUpperCase();

                CustomUserDetails userDetails = new CustomUserDetails(
                        Long.valueOf(userId),
                        username != null ? username : "unknown",
                        role,
                        "unknown@email.com",
                        Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
                );

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                userDetails,
                                null,
                                Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
                        );

                SecurityContextHolder.getContext().setAuthentication(authentication);
                log.warn("⚠️ Mode dégradé - User authentifié localement: ID {} - {}", userId, requestURI);

                // Continuer le traitement
                try {
                    filterChain.doFilter(null, response);
                } catch (ServletException e) {
                    log.error("Erreur Servlet en mode dégradé: {}", e.getMessage());
                }
            } else {
                sendErrorResponse(response, "Service d'authentification indisponible - Token invalide");
            }
        } catch (Exception e) {
            log.error("🚨 Erreur en mode dégradé: {}", e.getMessage());
            sendErrorResponse(response, "Impossible de valider le token");
        }
    }

    private void sendErrorResponse(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write(
                String.format("{\"error\": \"authentication_failed\", \"message\": \"%s\"}", message)
        );
    }
}