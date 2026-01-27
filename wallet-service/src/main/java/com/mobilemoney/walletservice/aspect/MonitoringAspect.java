// [file name]: MonitoringAspect.java
package com.mobilemoney.walletservice.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

@Aspect
@Component
@Slf4j
public class MonitoringAspect {

    private final ConcurrentMap<String, MethodMetrics> metricsMap = new ConcurrentHashMap<>();
    private final AtomicLong totalTransactions = new AtomicLong(0);
    private final AtomicLong totalVolume = new AtomicLong(0);

    @Pointcut("execution(* com.mobilemoney.walletservice.service.UniversalTransactionService.process*(..))")
    public void transactionMethods() {}

    @Pointcut("execution(* com.mobilemoney.walletservice.controller.*.*(..))")
    public void controllerMethods() {}

    @Pointcut("execution(* com.mobilemoney.walletservice.repository.*.*(..))")
    public void repositoryMethods() {}

    @Around("transactionMethods()")
    public Object monitorTransactionPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();

        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;

            // Mettre à jour les métriques
            updateTransactionMetrics(methodName, duration, true);

            // Log performance seulement si lent
            if (duration > 1000) { // Seuil à 1 seconde
                log.warn("🐌 Transaction lente: {} - {}ms", methodName, duration);
            }

            return result;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            updateTransactionMetrics(methodName, duration, false);
            log.error("💥 Erreur transaction {} après {}ms: {}", methodName, duration, e.getMessage());
            throw e;
        }
    }

    @Around("controllerMethods()")
    public Object monitorControllerPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();

        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;

            updateMethodMetrics("controller." + methodName, duration, true);

            if (duration > 500) { // Seuil à 500ms
                log.debug("⚡ Controller {} exécuté en {}ms", methodName, duration);
            }

            return result;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            updateMethodMetrics("controller." + methodName, duration, false);
            throw e;
        }
    }

    @Around("repositoryMethods()")
    public Object monitorRepositoryPerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();
        String methodName = joinPoint.getSignature().getName();

        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;

            updateMethodMetrics("repository." + methodName, duration, true);

            if (duration > 300) { // Seuil à 300ms
                log.debug("📊 Repository {} exécuté en {}ms", methodName, duration);
            }

            return result;

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            updateMethodMetrics("repository." + methodName, duration, false);
            throw e;
        }
    }

    private void updateTransactionMetrics(String methodName, long duration, boolean success) {
        MethodMetrics metrics = metricsMap.computeIfAbsent(methodName, k -> new MethodMetrics());
        metrics.recordExecution(duration, success);

        if (success && methodName.contains("process")) {
            totalTransactions.incrementAndGet();
        }
    }

    private void updateMethodMetrics(String fullMethodName, long duration, boolean success) {
        MethodMetrics metrics = metricsMap.computeIfAbsent(fullMethodName, k -> new MethodMetrics());
        metrics.recordExecution(duration, success);
    }

    // NOUVELLE MÉTHODE : Pour enregistrer le volume des transactions
    public void recordTransactionVolume(double amount) {
        if (amount > 0) {
            totalVolume.addAndGet((long) amount);
            log.debug("📈 Volume transaction enregistré: {} BIF", amount);
        }
    }

    // NOUVELLE MÉTHODE : Pour enregistrer les métriques de transaction détaillées
    public void recordTransactionMetrics(String transactionType, double amount, boolean success, long processingTime) {
        String metricKey = "transaction." + transactionType;
        MethodMetrics metrics = metricsMap.computeIfAbsent(metricKey, k -> new MethodMetrics());
        metrics.recordExecution(processingTime, success);

        if (success) {
            totalTransactions.incrementAndGet();
            totalVolume.addAndGet((long) amount);
        }

        log.debug("📊 Métriques transaction: type={}, montant={}, succès={}, temps={}ms",
                transactionType, amount, success, processingTime);
    }

    // Métriques exposées pour Prometheus/Actuator
    public ConcurrentMap<String, MethodMetrics> getMetrics() {
        return metricsMap;
    }

    public long getTotalTransactions() {
        return totalTransactions.get();
    }

    public long getTotalVolume() {
        return totalVolume.get();
    }

    // NOUVELLE MÉTHODE : Obtenir le volume moyen par transaction
    public double getAverageTransactionVolume() {
        long transactions = totalTransactions.get();
        long volume = totalVolume.get();
        return transactions > 0 ? (double) volume / transactions : 0.0;
    }

    // NOUVELLE MÉTHODE : Réinitialiser les métriques (pour les tests)
    public void resetMetrics() {
        metricsMap.clear();
        totalTransactions.set(0);
        totalVolume.set(0);
        log.info("🔄 Métriques monitoring réinitialisées");
    }

    public static class MethodMetrics {
        private final AtomicLong callCount = new AtomicLong(0);
        private final AtomicLong errorCount = new AtomicLong(0);
        private final AtomicLong totalTime = new AtomicLong(0);
        private final AtomicLong maxTime = new AtomicLong(0);

        public void recordExecution(long duration, boolean success) {
            callCount.incrementAndGet();
            if (!success) errorCount.incrementAndGet();
            totalTime.addAndGet(duration);
            maxTime.updateAndGet(current -> Math.max(current, duration));
        }

        public long getCallCount() { return callCount.get(); }
        public long getErrorCount() { return errorCount.get(); }
        public double getAverageTime() {
            return callCount.get() > 0 ? (double) totalTime.get() / callCount.get() : 0;
        }
        public long getMaxTime() { return maxTime.get(); }
        public double getErrorRate() {
            return callCount.get() > 0 ? (double) errorCount.get() / callCount.get() : 0;
        }

        // NOUVELLE MÉTHODE : Obtenir le temps total
        public long getTotalTime() { return totalTime.get(); }
    }
}