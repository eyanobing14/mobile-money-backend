// [file name]: FeeCalculationService.java
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.FeeCalculationResponse;
import com.mobilemoney.walletservice.entity.FeeConfiguration;
import com.mobilemoney.walletservice.repository.FeeConfigurationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class FeeCalculationService {

    private final FeeConfigurationRepository feeConfigurationRepository;

    // Cache en mémoire pour les calculs rapides de frais universels
    private final Map<String, BigDecimal> universalFeePercentages = new ConcurrentHashMap<>();

    public FeeCalculationService(FeeConfigurationRepository feeConfigurationRepository) {
        this.feeConfigurationRepository = feeConfigurationRepository;
        initializeUniversalFeePercentages();
    }

    /**
     * Initialise les pourcentages de frais universels selon la matrice des rôles
     */
    private void initializeUniversalFeePercentages() {
        // Transferts entre mêmes rôles
        universalFeePercentages.put("client_to_client", BigDecimal.valueOf(1.0));
        universalFeePercentages.put("agent_to_agent", BigDecimal.valueOf(1.0));
        universalFeePercentages.put("marchand_to_marchand", BigDecimal.valueOf(0.5));

        // Paiements marchands
        universalFeePercentages.put("client_to_marchand", BigDecimal.valueOf(0.5));
        universalFeePercentages.put("agent_to_marchand", BigDecimal.valueOf(0.5));

        // Autres combinaisons
        universalFeePercentages.put("client_to_agent", BigDecimal.valueOf(1.5));
        universalFeePercentages.put("agent_to_client", BigDecimal.valueOf(1.0));
        universalFeePercentages.put("marchand_to_client", BigDecimal.valueOf(1.0));
        universalFeePercentages.put("marchand_to_agent", BigDecimal.valueOf(1.5));

        log.info("✅ Pourcentages de frais universels initialisés: {} combinaisons", universalFeePercentages.size());
    }
    /**
     * Calcul des frais pour l'API publique (endpoint /calculate)
     */
    @Cacheable(value = "feeCalculations", key = "#typeFrais + '_' + #montant")
    public FeeCalculationResponse calculateFees(String typeFrais, BigDecimal montant) {
        log.debug("🧮 Calcul frais API: type={}, montant={}", typeFrais, montant);

        FeeConfiguration config = feeConfigurationRepository.findApplicableFee(typeFrais, montant)
                .orElseGet(() -> createDefaultFeeConfiguration(typeFrais));

        BigDecimal montantFrais = calculateFeeAmount(config, montant);
        BigDecimal partPlateforme = calculatePlatformShare(config, montantFrais);
        BigDecimal partAgent = calculateAgentShare(config, montantFrais);
        BigDecimal montantNet = montant.subtract(montantFrais);

        FeeCalculationResponse response = new FeeCalculationResponse(
                montantFrais,
                partPlateforme,
                partAgent,
                montantNet
        );

        log.info("✅ Frais calculés (API): {} BIF (plateforme: {} BIF, agent: {} BIF) pour {} BIF",
                montantFrais, partPlateforme, partAgent, montant);

        return response;
    }

    /**
     * NOUVELLE MÉTHODE: Calcul des frais pour le système de transactions universel
     */
    public BigDecimal calculateUniversalFees(String senderRole, String receiverRole, BigDecimal amount) {
        String feeKey = senderRole.toLowerCase() + "_to_" + receiverRole.toLowerCase();
        BigDecimal percentage = universalFeePercentages.getOrDefault(feeKey, BigDecimal.valueOf(1.0));

        // CORRECTION: Utiliser RoundingMode.HALF_UP au lieu de BigDecimal.ROUND_HALF_UP
        BigDecimal fees = amount.multiply(percentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        log.debug("🧮 Frais universels: {}→{} = {}% → {} BIF sur {} BIF",
                senderRole, receiverRole, percentage, fees, amount);

        return fees.max(BigDecimal.ZERO);
    }

    /**
     * NOUVELLE MÉTHODE: Calcul de la commission agent selon les règles métier
     */
    public BigDecimal calculateAgentCommission(BigDecimal totalFees, String senderRole, String receiverRole) {
        // Commission agent de 30% pour les transactions impliquant un agent
        boolean involvesAgent = "agent".equals(senderRole) || "agent".equals(receiverRole);

        if (involvesAgent && totalFees.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal commission = totalFees.multiply(BigDecimal.valueOf(0.3))
                    .setScale(2, RoundingMode.HALF_UP);
            log.debug("💰 Commission agent: {} BIF (30% de {} BIF)", commission, totalFees);
            return commission;
        }

        return BigDecimal.ZERO;
    }

    /**
     * NOUVELLE MÉTHODE: Calcul de la part plateforme
     */
    public BigDecimal calculatePlatformShare(BigDecimal totalFees, BigDecimal agentCommission) {
        BigDecimal platformShare = totalFees.subtract(agentCommission);
        log.debug("🏢 Part plateforme: {} BIF (total: {} BIF - agent: {} BIF)",
                platformShare, totalFees, agentCommission);
        return platformShare.max(BigDecimal.ZERO);
    }

    /**
     * Récupère la configuration des frais universels (pour l'administration)
     */
    public Map<String, BigDecimal> getUniversalFeePercentages() {
        return Map.copyOf(universalFeePercentages);
    }

    /**
     * Met à jour un pourcentage de frais universel (administration)
     */
    public void updateUniversalFeePercentage(String feeKey, BigDecimal newPercentage) {
        if (universalFeePercentages.containsKey(feeKey)) {
            universalFeePercentages.put(feeKey, newPercentage);
            log.info("🔄 Pourcentage frais mis à jour: {} = {}%", feeKey, newPercentage);

            // Invalider le cache des calculs
            evictFeeCache();
        } else {
            throw new IllegalArgumentException("Clé de frais non valide: " + feeKey);
        }
    }

    /**
     * Méthodes privées pour le calcul basé sur la configuration
     */
    private BigDecimal calculateFeeAmount(FeeConfiguration config, BigDecimal montant) {
        BigDecimal feeAmount = BigDecimal.ZERO;

        // Calcul basé sur le pourcentage
        if (config.getPourcentage() != null && config.getPourcentage().compareTo(BigDecimal.ZERO) > 0) {
            feeAmount = montant.multiply(config.getPourcentage())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }

        // Ajouter le montant fixe
        if (config.getMontantFixe() != null && config.getMontantFixe().compareTo(BigDecimal.ZERO) > 0) {
            feeAmount = feeAmount.add(config.getMontantFixe());
        }

        return feeAmount.max(BigDecimal.ZERO);
    }

    private BigDecimal calculatePlatformShare(FeeConfiguration config, BigDecimal totalFees) {
        if (config.getPartPlateforme() != null && config.getPartPlateforme().compareTo(BigDecimal.ZERO) > 0) {
            return totalFees.multiply(config.getPartPlateforme())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal calculateAgentShare(FeeConfiguration config, BigDecimal totalFees) {
        if (config.getPartAgent() != null && config.getPartAgent().compareTo(BigDecimal.ZERO) > 0) {
            return totalFees.multiply(config.getPartAgent())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    private FeeConfiguration createDefaultFeeConfiguration(String typeFrais) {
        FeeConfiguration config = new FeeConfiguration();
        config.setTypeFrais(typeFrais);
        config.setBeneficiaire("plateforme");
        config.setPartPlateforme(BigDecimal.valueOf(70.00));
        config.setPartAgent(BigDecimal.valueOf(30.00));

        // Configuration par défaut selon le type
        switch (typeFrais) {
            case "cash_in", "deposit" -> {
                config.setPourcentage(BigDecimal.valueOf(1.0));
                config.setMontantFixe(BigDecimal.valueOf(100.00));
            }
            case "cash_out", "withdrawal" -> {
                config.setPourcentage(BigDecimal.valueOf(1.5));
                config.setMontantFixe(BigDecimal.valueOf(200.00));
            }
            case "transfert", "transfer" -> {
                config.setPourcentage(BigDecimal.valueOf(1.0));
                config.setMontantFixe(BigDecimal.valueOf(50.00));
            }
            case "paiement_marchand", "payment" -> {
                config.setPourcentage(BigDecimal.valueOf(0.5));
                config.setMontantFixe(BigDecimal.valueOf(25.00));
            }
            default -> {
                config.setPourcentage(BigDecimal.valueOf(1.0));
                config.setMontantFixe(BigDecimal.valueOf(100.00));
            }
        }

        config.setMinMontant(BigDecimal.valueOf(100.00));
        config.setMaxMontant(BigDecimal.valueOf(1000000.00));

        FeeConfiguration savedConfig = feeConfigurationRepository.save(config);
        log.warn("⚠️ Configuration de frais par défaut créée pour: {}", typeFrais);

        return savedConfig;
    }

    /**
     * Nettoyage périodique du cache
     */
    @Scheduled(fixedRate = 300000) // Toutes les 5 minutes
    @CacheEvict(value = "feeCalculations", allEntries = true)
    public void evictFeeCache() {
        log.debug("🧹 Cache des frais nettoyé");
    }


    /**
     * Vérifie si une configuration existe
     */
    public boolean isFeeConfigurationExists(String typeFrais) {
        return feeConfigurationRepository.existsByTypeFrais(typeFrais);
    }

    // Exception métier
    public static class FeeConfigurationNotFoundException extends RuntimeException {
        public FeeConfigurationNotFoundException(String message) { super(message); }
    }

    public static class InvalidFeeConfigurationException extends RuntimeException {
        public InvalidFeeConfigurationException(String message) { super(message); }
    }
}