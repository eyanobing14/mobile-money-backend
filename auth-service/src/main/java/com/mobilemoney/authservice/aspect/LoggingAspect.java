package com.mobilemoney.authservice.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Slf4j
public class LoggingAspect {

    @Before("execution(* com.mobilemoney.authservice.service.*.*(..))")
    public void logServiceMethodCall(JoinPoint joinPoint) {
        log.info("🔍 Service appelé: {} avec args: {}",
                joinPoint.getSignature().getName(),
                joinPoint.getArgs());
    }

    @Before("execution(* com.mobilemoney.authservice.controller.*.*(..))")
    public void logControllerMethodCall(JoinPoint joinPoint) {
        log.info("🎯 Controller appelé: {}", joinPoint.getSignature().getName());
    }

    @AfterReturning(pointcut = "execution(* com.mobilemoney.authservice.service.AuthService.login(..))", returning = "result")
    public void logSuccessfulLogin(JoinPoint joinPoint, Object result) {
        log.info("✅ Login réussi - Token généré");
    }

    @AfterThrowing(pointcut = "execution(* com.mobilemoney.authservice.service.*.*(..))", throwing = "ex")
    public void logServiceException(JoinPoint joinPoint, Exception ex) {
        log.error("❌ Erreur dans {}: {}", joinPoint.getSignature().getName(), ex.getMessage());
    }

    @AfterThrowing(pointcut = "execution(* com.mobilemoney.authservice.controller.*.*(..))", throwing = "ex")
    public void logControllerException(JoinPoint joinPoint, Exception ex) {
        log.warn("⚠️ Exception contrôlée dans {}: {}", joinPoint.getSignature().getName(), ex.getMessage());
    }
}