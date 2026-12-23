package com.mobilemoney.authservice.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Slf4j
public class MonitoringAspect {

    @Around("execution(* com.mobilemoney.authservice.controller.*.*(..))")
    public Object monitorControllerPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;

            if (duration > 1000) { // Seuil à 1 seconde
                log.warn("🐌 Performance lente dans {}: {}ms", joinPoint.getSignature().getName(), duration);
            } else {
                log.debug("⚡ {} exécuté en {}ms", joinPoint.getSignature().getName(), duration);
            }

            return result;
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("💥 Erreur après {}ms dans {}: {}", duration, joinPoint.getSignature().getName(), e.getMessage());
            throw e;
        }
    }

    @Around("execution(* com.mobilemoney.authservice.service.AuthService.login(..))")
    public Object monitorLoginPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        Object result = joinPoint.proceed();
        long duration = System.currentTimeMillis() - startTime;

        log.info("🔐 Login traité en {}ms", duration);
        return result;
    }
}