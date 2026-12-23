package com.mobilemoney.userservice.config;

import com.mobilemoney.userservice.client.AuthServiceClient;
import com.mobilemoney.userservice.dto.TokenValidationRequest;
import com.mobilemoney.userservice.dto.TokenValidationResponse;
import com.mobilemoney.userservice.entity.User;
import com.mobilemoney.userservice.repository.UserRepository;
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
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        String requestURI = request.getRequestURI();

        log.info("🔐 DEBUT FILTRE JWT pour: {}", requestURI);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("⚠️ Pas de token Bearer pour: {}", requestURI);
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);
        log.debug("🔐 Token reçu ({} caractères)", token.length());

        try {
            // VALIDATION LOCALE
            log.info("🔐 Validation locale du token...");
            if (!jwtUtil.validateTokenLocally(token)) {
                log.error("🚨 Token invalide localement pour: {}", requestURI);
                sendErrorResponse(response, "Token invalide");
                return;
            }

            // APPEL AUTH SERVICE
            log.info("🔐 Appel à Auth Service pour validation...");
            ResponseEntity<TokenValidationResponse> validationResponse = authServiceClient.validateToken(
                    new TokenValidationRequest(token)
            );

            // ANALYSE RÉPONSE
            log.info("🔐 Réponse Auth Service - Status: {}", validationResponse.getStatusCode());

            TokenValidationResponse validation = validationResponse.getBody();
            log.info("🔐 Body Auth Service - Valid: {}, Role: {}, UserId: {}",
                    validation != null ? validation.valid() : "null",
                    validation != null ? validation.role() : "null",
                    validation != null ? validation.userId() : "null");

            if (validation == null) {
                log.error("🚨 Réponse Auth Service - Body NULL");
                sendErrorResponse(response, "Erreur de validation du token");
                return;
            }

            if (!validation.valid()) {
                log.error("🚨 Token invalide selon Auth Service: {}", validation.message());
                sendErrorResponse(response, "Token invalide: " + validation.message());
                return;
            }

            if (!Boolean.TRUE.equals(validation.isActive())) {
                log.error("🚨 Compte inactif selon Auth Service");
                sendErrorResponse(response, "Compte désactivé");
                return;
            }

            // SUCCÈS - CRÉATION AUTHENTICATION
            log.info("✅ Token validé - User: {}, Role: {}", validation.username(), validation.role());

            String roleAuthority = "ROLE_" + validation.role().toUpperCase();

            CustomUserDetails userDetails = new CustomUserDetails(
                    validation.userId(),
                    validation.username(),
                    validation.role(),
                    Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
            );

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
                    );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.info("✅ Authentication établie pour: {}", validation.username());

        } catch (FeignException e) {
            log.error("🚨 ERREUR Feign vers Auth Service: Status: {}, Message: {}", e.status(), e.getMessage());
            log.error("🚨 Content: {}", e.contentUTF8());
            handleDegradedMode(token, response, filterChain);
            return;
        } catch (Exception e) {
            log.error("🚨 ERREUR CRITIQUE dans JwtAuthenticationFilter: {}", e.getMessage(), e);
            sendErrorResponse(response, "Erreur d'authentification: " + e.getMessage());
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void handleDegradedMode(String token, HttpServletResponse response, FilterChain filterChain)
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
                        Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
                );

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                userDetails,
                                null,
                                Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
                        );

                SecurityContextHolder.getContext().setAuthentication(authentication);
                log.warn("⚠️ Mode dégradé - User authentifié localement: ID {}", userId);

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