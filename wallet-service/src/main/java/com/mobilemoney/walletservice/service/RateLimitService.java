// [file name]: RateLimitService.java
package com.mobilemoney.walletservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Slf4j
@Service
public class RateLimitService {

    private final ConcurrentMap<String, RequestCounter> requestCounters = new ConcurrentHashMap<>();

    // Configuration des limites
    private static final int MAX_REQUESTS_PER_MINUTE = 60; // 1 req/sec
    private static final int MAX_REQUESTS_PER_HOUR = 1000; // ~16 req/min
    private static final int MAX_TRANSACTIONS_PER_DAY = 50;

    public boolean isRateLimited(String identifier, RateLimitType type) {
        String key = identifier + "_" + type.name();
        RequestCounter counter = requestCounters.computeIfAbsent(key, k -> new RequestCounter());

        return counter.isLimitExceeded(type);
    }

    public void recordRequest(String identifier, RateLimitType type) {
        String key = identifier + "_" + type.name();
        RequestCounter counter = requestCounters.computeIfAbsent(key, k -> new RequestCounter());
        counter.recordRequest(type);
    }

    public void cleanupExpiredCounters() {
        LocalDateTime now = LocalDateTime.now();
        requestCounters.entrySet().removeIf(entry ->
                entry.getValue().isExpired(now));
    }

    private static class RequestCounter {
        private int minuteCount = 0;
        private int hourCount = 0;
        private int dayCount = 0;
        private LocalDateTime minuteWindowStart = LocalDateTime.now();
        private LocalDateTime hourWindowStart = LocalDateTime.now();
        private LocalDateTime dayWindowStart = LocalDateTime.now();

        public synchronized boolean isLimitExceeded(RateLimitType type) {
            updateCounters();

            return switch (type) {
                case API_CALL -> minuteCount >= MAX_REQUESTS_PER_MINUTE ||
                        hourCount >= MAX_REQUESTS_PER_HOUR;
                case TRANSACTION -> dayCount >= MAX_TRANSACTIONS_PER_DAY;
            };
        }

        public synchronized void recordRequest(RateLimitType type) {
            updateCounters();

            switch (type) {
                case API_CALL -> {
                    minuteCount++;
                    hourCount++;
                }
                case TRANSACTION -> dayCount++;
            }
        }

        private void updateCounters() {
            LocalDateTime now = LocalDateTime.now();

            // Réinitialiser le compteur minute si nécessaire
            if (minuteWindowStart.plusMinutes(1).isBefore(now)) {
                minuteCount = 0;
                minuteWindowStart = now;
            }

            // Réinitialiser le compteur heure si nécessaire
            if (hourWindowStart.plusHours(1).isBefore(now)) {
                hourCount = 0;
                hourWindowStart = now;
            }

            // Réinitialiser le compteur jour si nécessaire
            if (dayWindowStart.plusDays(1).isBefore(now)) {
                dayCount = 0;
                dayWindowStart = now;
            }
        }

        public boolean isExpired(LocalDateTime now) {
            return minuteWindowStart.plusDays(1).isBefore(now);
        }
    }

    public enum RateLimitType {
        API_CALL,
        TRANSACTION
    }
}