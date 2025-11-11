package com.mobilemoney.userservice.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Slf4j
public class MonitoringAspect {

    @Around("execution(* com.mobilemoney.userservice.controller.UserController.*(..))")
    public Object monitorControllerPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();

        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;

            // LOG PERFORMANCE SEULEMENT SI LENT
            if (duration > 500) { // Seuil à 500ms
                log.warn("🐌 Performance lente dans {}: {}ms", methodName, duration);
            }

            return result;
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.error("💥 Erreur après {}ms dans {}: {}", duration, methodName, e.getMessage());
            throw e;
        }
    }

    @Around("execution(* com.mobilemoney.userservice.service.UserService.get*(..))")
    public Object monitorServicePerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        Object result = joinPoint.proceed();
        long duration = System.currentTimeMillis() - startTime;

        // LOG PERFORMANCE SERVICE
        if (duration > 300) {
            log.debug("⚡ {} exécuté en {}ms", joinPoint.getSignature().getName(), duration);
        }

        return result;
    }
}