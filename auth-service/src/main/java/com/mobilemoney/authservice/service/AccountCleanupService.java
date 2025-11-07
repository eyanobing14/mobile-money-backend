package com.mobilemoney.authservice.service;

import com.mobilemoney.authservice.repository.UserRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AccountCleanupService {

    private final UserRepo userRepo;

    // Exécuté toutes les 30 minutes pour débloquer les comptes dont le temps de verrouillage est expiré
    @Scheduled(fixedRate = 1800000) // 30 minutes en millisecondes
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