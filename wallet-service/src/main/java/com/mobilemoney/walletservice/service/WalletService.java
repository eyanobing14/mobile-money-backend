// [file name]: WalletService.java - CORRIGÉ
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.WalletResponse;
import com.mobilemoney.walletservice.entity.Transaction;
import com.mobilemoney.walletservice.entity.Wallet;
import com.mobilemoney.walletservice.repository.TransactionRepository;
import com.mobilemoney.walletservice.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;

    @Transactional(readOnly = true)
    public WalletResponse getMyWallet(Long userId) {
        log.info("📱 Récupération portefeuille pour user: {}", userId);

        // ✅ FORCER LA CRÉATION AVANT LA LECTURE
        Wallet wallet = getOrCreateWallet(userId);

        // Récupérer la dernière transaction
        Optional<Transaction> lastTransaction = transactionRepository.findLastTransactionByUserId(userId);

        // Compter le nombre total de transactions
        Long totalTransactions = transactionRepository.countTransactionsByUserId(userId);

        return new WalletResponse(
                wallet.getIdUser(),
                wallet.getSolde(),
                "BIF",
                wallet.getUpdatedAt(),
                lastTransaction.map(Transaction::getDate).orElse(null),
                totalTransactions
        );
    }

    @Transactional(readOnly = true)
    public BigDecimal getMyBalance(Long userId) {
        log.debug("💰 Récupération solde pour user: {}", userId);

        // ✅ UTILISER LA MÉTHODE UNIFIÉE
        Wallet wallet = getOrCreateWallet(userId);
        return wallet.getSolde();
    }

    // ✅ NOUVELLE MÉTHODE UNIFIÉE POUR OBTENIR OU CRÉER LE WALLET
    @Transactional
    public Wallet getOrCreateWallet(Long userId) {
        return walletRepository.findByIdUser(userId)
                .orElseGet(() -> {
                    log.info("🆕 Création automatique du wallet pour user: {}", userId);
                    Wallet newWallet = new Wallet(userId);
                    return walletRepository.save(newWallet);
                });
    }

    private void updateWalletTimestamp(Long userId) {
        walletRepository.findByIdUser(userId).ifPresent(wallet -> {
            wallet.setUpdatedAt(LocalDateTime.now());
            walletRepository.save(wallet);
        });
    }

    @Transactional
    public void decrementBalance(Long userId, BigDecimal amount) {
        log.info("➖ Décrémentation solde: {} BIF pour user: {}", amount, userId);

        // ✅ GARANTIR QUE LE WALLET EXISTE
        getOrCreateWallet(userId);

        int updated = walletRepository.decrementBalance(userId, amount);
        if (updated == 0) {
            throw new InsufficientBalanceException("Solde insuffisant pour user: " + userId);
        }

        updateWalletTimestamp(userId);
        log.info("✅ Solde décrémenté avec succès");
    }

    @Transactional
    public void createWalletForUser(Long userId) {
        if (!walletRepository.existsByIdUser(userId)) {
            try {
                Wallet wallet = new Wallet(userId);
                walletRepository.save(wallet);
                log.info("🆕 Portefeuille créé pour user: {}", userId);
            } catch (Exception e) {
                log.error("❌ Erreur création portefeuille pour user {}: {}", userId, e.getMessage());
                throw new RuntimeException("Erreur lors de la création du portefeuille: " + e.getMessage());
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean hasSufficientBalance(Long userId, BigDecimal amount) {
        // ✅ UTILISER LA MÉTHODE UNIFIÉE
        Wallet wallet = getOrCreateWallet(userId);
        return wallet.getSolde().compareTo(amount) >= 0;
    }

    @Transactional
    public void incrementBalance(Long userId, BigDecimal amount) {
        // ✅ UTILISER LA MÉTHODE UNIFIÉE
        getOrCreateWallet(userId);
        walletRepository.incrementBalance(userId, amount);
        updateWalletTimestamp(userId);
    }

    // ✅ MÉTHODE POUR VÉRIFIER L'EXISTENCE SANS CRÉATION
    @Transactional(readOnly = true)
    public boolean walletExists(Long userId) {
        return walletRepository.existsByIdUser(userId);
    }

    // Exceptions métier
    public static class WalletNotFoundException extends RuntimeException {
        public WalletNotFoundException(String message) { super(message); }
    }

    public static class InsufficientBalanceException extends RuntimeException {
        public InsufficientBalanceException(String message) { super(message); }
    }
}