package com.mobilemoney.authservice.service;

import com.mobilemoney.authservice.repository.RefreshTokenRepo;
import com.mobilemoney.authservice.repository.UserRepo;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AccountCleanupService {
    private final UserRepo userRepo;
    private final RefreshTokenRepo refreshTokenRepo;

    @Scheduled(fixedRate = 1800000) // 30 minutes
    @Transactional
    public void unlockExpiredAccounts() {
        userRepo.findAll().forEach(user -> {
            if (user.getAccountLockedUntil() != null &&
                    LocalDateTime.now().isAfter(user.getAccountLockedUntil())) {
                user.setAccountLockedUntil(null);
                user.setIsActive(true);
                user.setFailedLoginAttempts(0);
                userRepo.save(user);
            }
        });
    }
}