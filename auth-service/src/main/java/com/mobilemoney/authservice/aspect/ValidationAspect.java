package com.mobilemoney.authservice.aspect;

import com.mobilemoney.authservice.dto.RegisterRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Slf4j
public class ValidationAspect {

    @Before("execution(* com.mobilemoney.authservice.service.AuthService.register(..)) && args(registerRequest)")
    public void validateRegisterRequest(RegisterRequest registerRequest) {
        log.info("📋 Validation pré-inscription pour: {}", registerRequest.username());

        // Validation additionnelle sans remplacer les validations existantes
        if (registerRequest.role() == null || registerRequest.role().isBlank()) {
            log.warn("⚠️ Tentative d'inscription sans rôle spécifié");
        }

        if (registerRequest.username() != null && registerRequest.username().length() < 3) {
            log.warn("⚠️ Username trop court: {}", registerRequest.username());
        }
    }

    @Before("execution(* com.mobilemoney.authservice.service.AuthService.login(..)) && args(loginRequest)")
    public void validateLoginRequest(com.mobilemoney.authservice.dto.LoginRequest loginRequest) {
        log.info("🔐 Tentative de login avec identifiant: {}", loginRequest.identifier());

        if (loginRequest.identifier() == null || loginRequest.identifier().isBlank()) {
            log.warn("🚨 Tentative de login sans identifiant");
        }
    }
}