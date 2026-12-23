package com.mobilemoney.userservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mobilemoney.userservice.dto.ErrorResponse;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDateTime;

@Component
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException, ServletException {

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");

        ErrorResponse errorResponse = new ErrorResponse(
                "access_denied",
                "Vous n'avez pas les permissions nécessaires pour accéder à cette ressource. Rôle requis: ADMIN ou SUPER_ADMIN. Rôle actuel: " + getCurrentUserRole(request),
                LocalDateTime.now()
        );

        response.getWriter().write(objectMapper.writeValueAsString(errorResponse));
    }

    private String getCurrentUserRole(HttpServletRequest request) {
        // Log supplémentaire pour debug
        if (request.getUserPrincipal() != null) {
            return request.getUserPrincipal().getName() + " (rôle inconnu)";
        }
        return "non authentifié";
    }
}