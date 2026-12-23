// [file name]: WalletService.java - CORRIGÉ FINAL
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.AgentCommissionResponse;
import com.mobilemoney.walletservice.dto.WalletResponse;
import com.mobilemoney.walletservice.entity.AgentCommission;
import com.mobilemoney.walletservice.entity.Transaction;
import com.mobilemoney.walletservice.entity.Wallet;
import com.mobilemoney.walletservice.repository.AgentCommissionRepository;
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
    private final AgentCommissionRepository agentCommissionRepository;

    // ✅ CORRECTION : Utiliser getOrCreateWallet au lieu de findWalletByUserId
    @Transactional(readOnly = true)
    public WalletResponse getMyWallet(Long userId) {
        log.info("📱 Récupération portefeuille pour user: {}", userId);

        // ✅ CORRECTION : Utiliser getOrCreateWallet pour garantir l'existence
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

        // ✅ CORRECTION CRITIQUE : Utiliser getOrCreateWallet au lieu de findWalletByUserId
        Wallet wallet = getOrCreateWallet(userId);
        return wallet.getSolde();
    }

    // ✅ MÉTHODE POUR LIRE SANS CRÉER (pour les vérifications)
    private Wallet findWalletByUserId(Long userId) {
        return walletRepository.findByIdUser(userId)
                .orElseThrow(() -> {
                    log.error("❌ Wallet non trouvé pour user: {}", userId);
                    return new WalletNotFoundException("Wallet non trouvé pour l'utilisateur: " + userId);
                });
    }

    // ✅ MÉTHODE PRINCIPALE - GARANTIE L'EXISTENCE DU WALLET
    @Transactional
    public Wallet getOrCreateWallet(Long userId) {
        return walletRepository.findByIdUser(userId)
                .orElseGet(() -> {
                    log.info("🆕 Création automatique du wallet pour user: {}", userId);
                    Wallet newWallet = new Wallet(userId);
                    Wallet savedWallet = walletRepository.save(newWallet);
                    log.info("✅ Wallet créé avec ID: {}", savedWallet.getIdUser());
                    return savedWallet;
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

    @Transactional(readOnly = true)
    public AgentCommissionResponse getAgentCommissions(Long agentId) {
        log.info("💰 Récupération commissions pour agent: {}", agentId);

        // Récupérer les totaux
        BigDecimal totalEarned = agentCommissionRepository.getTotalEarnedCommissions(agentId);
        BigDecimal totalPaid = agentCommissionRepository.getTotalPaidCommissions(agentId);
        BigDecimal pending = agentCommissionRepository.getTotalPendingCommissions(agentId);

        // Récupérer les détails des commissions
        var commissions = agentCommissionRepository.findByIdAgent(agentId, org.springframework.data.domain.Pageable.unpaged())
                .getContent()
                .stream()
                .map(commission -> new AgentCommissionResponse.CommissionDetail(
                        commission.getIdCommission(),
                        commission.getIdTransaction(),
                        "commission",
                        commission.getMontant(),
                        commission.getDateAttribution().toLocalDate(),
                        commission.getStatus()
                ))
                .toList();

        return new AgentCommissionResponse(
                agentId,
                "AG" + String.format("%03d", agentId),
                totalEarned,
                totalPaid,
                pending,
                new AgentCommissionResponse.CommissionPeriod(
                        java.time.LocalDate.now().withDayOfMonth(1),
                        java.time.LocalDate.now()
                ),
                commissions
        );
    }

    @Transactional
    public WalletResponse createWalletForAdmin(Long userId) {
        log.info("🔄 Tentative de création d'un portefeuille admin pour l'utilisateur: {}", userId);

        // Vérifier si un portefeuille existe déjà
        if (walletRepository.existsByIdUser(userId)) {
            log.warn("❌ Un portefeuille existe déjà pour l'utilisateur: {}", userId);
            throw new IllegalStateException("Un portefeuille existe déjà pour cet utilisateur");
        }

        // Créer et sauvegarder le nouveau portefeuille
        Wallet wallet = new Wallet(userId);
        wallet.setSolde(BigDecimal.ZERO);
        wallet = walletRepository.save(wallet);

        log.info("✅ Portefeuille créé avec succès pour l'utilisateur: {}", userId);

        // Retourner la réponse avec les détails du portefeuille
        return new WalletResponse(
                wallet.getIdUser(),
                wallet.getSolde(),
                "BIF",
                wallet.getUpdatedAt(),
                null, // Pas de dernière transaction
                0L    // Aucune transaction
        );
    }

    // Exceptions métier
    public static class WalletNotFoundException extends RuntimeException {
        public WalletNotFoundException(String message) { super(message); }
    }

    public static class InsufficientBalanceException extends RuntimeException {
        public InsufficientBalanceException(String message) { super(message); }
    }
}