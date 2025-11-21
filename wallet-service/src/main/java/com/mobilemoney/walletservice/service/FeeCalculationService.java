// [file name]: FeeCalculationService.java
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.FeeCalculationResponse;
import com.mobilemoney.walletservice.entity.FeeConfiguration;
import com.mobilemoney.walletservice.repository.FeeConfigurationRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeeCalculationService {

    private final FeeConfigurationRepository feeConfigurationRepository;

    @PostConstruct
    public void initialize() {
        try {
            initializeAllFeeConfigurations();
            log.info("✅ Toutes les configurations de frais ont été initialisées en BD");
        } catch (Exception e) {
            log.error("❌ Erreur lors de l'initialisation des configurations de frais: {}", e.getMessage());
            log.warn("⚠️ Le système utilisera les valeurs par défaut en attendant");
        }
    }

    /**
     * Initialise TOUTES les configurations de frais dans la BD
     */
    private void initializeAllFeeConfigurations() {
        // 1. FRAIS STANDARDS (pour /calculate et transactions)
        List<FeeConfiguration> standardFees = List.of(
                createStandardFeeConfig("transfert", BigDecimal.valueOf(1.0), BigDecimal.valueOf(50.00),
                        BigDecimal.valueOf(100.00), BigDecimal.valueOf(1000000.00),
                        BigDecimal.valueOf(100.00), BigDecimal.valueOf(0.00), "Transfert entre utilisateurs"),

                createStandardFeeConfig("cash_in", BigDecimal.valueOf(1.0), BigDecimal.valueOf(100.00),
                        BigDecimal.valueOf(100.00), BigDecimal.valueOf(1000000.00),
                        BigDecimal.valueOf(70.00), BigDecimal.valueOf(30.00), "Dépôt cash-in"),

                createStandardFeeConfig("cash_out", BigDecimal.valueOf(1.5), BigDecimal.valueOf(200.00),
                        BigDecimal.valueOf(100.00), BigDecimal.valueOf(1000000.00),
                        BigDecimal.valueOf(70.00), BigDecimal.valueOf(30.00), "Retrait cash-out"),

                createStandardFeeConfig("paiement_marchand", BigDecimal.valueOf(0.5), BigDecimal.valueOf(25.00),
                        BigDecimal.valueOf(100.00), BigDecimal.valueOf(1000000.00),
                        BigDecimal.valueOf(100.00), BigDecimal.valueOf(0.00), "Paiement marchand")
        );

        // 2. FRAIS UNIVERSELS (pour transactions entre rôles spécifiques)
        List<FeeConfiguration> universalFees = List.of(
                createUniversalFeeConfig("client_to_client", BigDecimal.valueOf(1.0), "Transfert entre clients"),
                createUniversalFeeConfig("agent_to_agent", BigDecimal.valueOf(1.0), "Transfert entre agents"),
                createUniversalFeeConfig("marchand_to_marchand", BigDecimal.valueOf(0.5), "Transfert entre marchands"),
                createUniversalFeeConfig("client_to_marchand", BigDecimal.valueOf(0.5), "Paiement client→marchand"),
                createUniversalFeeConfig("agent_to_marchand", BigDecimal.valueOf(0.5), "Paiement agent→marchand"),
                createUniversalFeeConfig("client_to_agent", BigDecimal.valueOf(1.5), "Dépôt client→agent"),
                createUniversalFeeConfig("agent_to_client", BigDecimal.valueOf(1.0), "Retrait agent→client"),
                createUniversalFeeConfig("marchand_to_client", BigDecimal.valueOf(1.0), "Remboursement marchand→client"),
                createUniversalFeeConfig("marchand_to_agent", BigDecimal.valueOf(1.5), "Transaction marchand→agent")
        );

        int standardCreated = initializeFeeConfigs(standardFees, "standard");
        int universalCreated = initializeFeeConfigs(universalFees, "universel");

        log.info("✅ Configurations de frais initialisées: {} standards, {} universels",
                standardCreated, universalCreated);
    }

    private int initializeFeeConfigs(List<FeeConfiguration> fees, String categorie) {
        int createdCount = 0;
        for (FeeConfiguration fee : fees) {
            if (!feeConfigurationRepository.existsByTypeFraisAndCategorie(fee.getTypeFrais(), categorie)) {
                try {
                    feeConfigurationRepository.save(fee);
                    createdCount++;
                    log.debug("✅ Configuration {} créée: {} = {}%", categorie, fee.getTypeFrais(), fee.getPourcentage());
                } catch (Exception e) {
                    log.warn("⚠️ Impossible de créer la configuration {} {}: {}", categorie, fee.getTypeFrais(), e.getMessage());
                }
            }
        }
        return createdCount;
    }

    private FeeConfiguration createStandardFeeConfig(String typeFrais, BigDecimal percentage, BigDecimal montantFixe,
                                                     BigDecimal minMontant, BigDecimal maxMontant,
                                                     BigDecimal partPlateforme, BigDecimal partAgent, String description) {
        FeeConfiguration config = new FeeConfiguration();
        config.setTypeFrais(typeFrais);
        config.setPourcentage(percentage);
        config.setMontantFixe(montantFixe);
        config.setMinMontant(minMontant);
        config.setMaxMontant(maxMontant);
        config.setBeneficiaire("plateforme");
        config.setPartPlateforme(partPlateforme);
        config.setPartAgent(partAgent);
        config.setCategorie("standard");
        return config;
    }

    private FeeConfiguration createUniversalFeeConfig(String typeFrais, BigDecimal percentage, String description) {
        FeeConfiguration config = new FeeConfiguration();
        config.setTypeFrais(typeFrais);
        config.setPourcentage(percentage);
        config.setMontantFixe(BigDecimal.ZERO);
        config.setMinMontant(BigDecimal.ZERO);
        config.setMaxMontant(BigDecimal.valueOf(10000000.00));
        config.setBeneficiaire("plateforme");
        config.setPartPlateforme(BigDecimal.valueOf(100.00));
        config.setPartAgent(BigDecimal.ZERO);
        config.setCategorie("universel");
        return config;
    }

    /**
     * MÉTHODE UNIFIÉE: Calcul des frais depuis la BD
     * Utilisée par /calculate ET par les transactions réelles
     */
    public BigDecimal calculateFeesFromDatabase(String transactionType, BigDecimal amount) {
        log.debug("🧮 Calcul frais depuis BD: type={}, montant={}", transactionType, amount);

        try {
            // Chercher d'abord dans les frais standards
            Optional<FeeConfiguration> configOpt = feeConfigurationRepository.findApplicableFee(transactionType, amount);

            if (configOpt.isPresent()) {
                FeeConfiguration config = configOpt.get();
                BigDecimal fees = calculateFeeAmount(config, amount);
                log.debug("✅ Frais calculés depuis BD (standard): {} BIF pour {} BIF", fees, amount);
                return fees;
            }

            // Si pas trouvé, chercher dans les frais universels
            configOpt = feeConfigurationRepository.findByTypeFraisAndCategorie(transactionType, "universel");
            if (configOpt.isPresent()) {
                FeeConfiguration config = configOpt.get();
                BigDecimal fees = amount.multiply(config.getPourcentage())
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                log.debug("✅ Frais calculés depuis BD (universel): {} BIF pour {} BIF", fees, amount);
                return fees.max(BigDecimal.ZERO);
            }

        } catch (Exception e) {
            log.error("❌ Erreur calcul frais depuis BD: {}", e.getMessage());
        }

        // Fallback: utiliser les valeurs par défaut
        return calculateDefaultFees(transactionType, amount);
    }

    /**
     * Fallback en cas d'erreur BD
     */
    private BigDecimal calculateDefaultFees(String transactionType, BigDecimal amount) {
        // Utiliser HashMap au lieu de Map.of() pour éviter l'erreur
        Map<String, BigDecimal> defaultPercentages = new HashMap<>();
        defaultPercentages.put("transfert", BigDecimal.valueOf(1.0));
        defaultPercentages.put("cash_in", BigDecimal.valueOf(1.0));
        defaultPercentages.put("cash_out", BigDecimal.valueOf(1.5));
        defaultPercentages.put("paiement_marchand", BigDecimal.valueOf(0.5));
        defaultPercentages.put("client_to_client", BigDecimal.valueOf(1.0));
        defaultPercentages.put("agent_to_agent", BigDecimal.valueOf(1.0));
        defaultPercentages.put("marchand_to_marchand", BigDecimal.valueOf(0.5));
        defaultPercentages.put("client_to_marchand", BigDecimal.valueOf(0.5));
        defaultPercentages.put("agent_to_marchand", BigDecimal.valueOf(0.5));
        defaultPercentages.put("client_to_agent", BigDecimal.valueOf(1.5));
        defaultPercentages.put("agent_to_client", BigDecimal.valueOf(1.0));
        defaultPercentages.put("marchand_to_client", BigDecimal.valueOf(1.0));
        defaultPercentages.put("marchand_to_agent", BigDecimal.valueOf(1.5));

        BigDecimal percentage = defaultPercentages.getOrDefault(transactionType, BigDecimal.valueOf(1.0));
        BigDecimal fees = amount.multiply(percentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        log.warn("⚠️ Utilisation frais par défaut pour {}: {}% → {} BIF",
                transactionType, percentage, fees);

        return fees.max(BigDecimal.ZERO);
    }

    /**
     * Pour l'endpoint /calculate - utilise la BD
     */
    @Cacheable(value = "feeCalculations", key = "#typeFrais + '_' + #montant")
    public FeeCalculationResponse calculateFees(String typeFrais, BigDecimal montant) {
        log.debug("🧮 Calcul frais API: type={}, montant={}", typeFrais, montant);

        // Utiliser la méthode unifiée qui va chercher en BD
        BigDecimal montantFrais = calculateFeesFromDatabase(typeFrais, montant);

        // Pour la répartition, on doit récupérer la configuration complète
        FeeConfiguration config = feeConfigurationRepository.findApplicableFee(typeFrais, montant)
                .orElseGet(() -> getDefaultConfigForType(typeFrais));

        BigDecimal partPlateforme = calculatePlatformShare(config, montantFrais);
        BigDecimal partAgent = calculateAgentShare(config, montantFrais);
        BigDecimal montantNet = montant.subtract(montantFrais);

        FeeCalculationResponse response = new FeeCalculationResponse(
                montantFrais,
                partPlateforme,
                partAgent,
                montantNet
        );

        log.info("✅ Frais calculés (API depuis BD): {} BIF (plateforme: {} BIF, agent: {} BIF) pour {} BIF",
                montantFrais, partPlateforme, partAgent, montant);

        return response;
    }

    /**
     * MÉTHODE UNIFIÉE POUR LES TRANSACTIONS
     */
    public BigDecimal calculateUniversalFees(String senderRole, String receiverRole, BigDecimal amount) {
        // Déterminer le type de transaction selon les rôles
        String transactionType = determineTransactionType(senderRole, receiverRole);

        // Utiliser la méthode unifiée qui va chercher en BD
        return calculateFeesFromDatabase(transactionType, amount);
    }

    /**
     * Détermine le type de transaction selon les rôles
     */
    private String determineTransactionType(String senderRole, String receiverRole) {
        // Mapping direct entre rôles et types de transaction
        if ("client".equals(senderRole) && "marchand".equals(receiverRole)) {
            return "paiement_marchand";
        } else if ("agent".equals(senderRole) && "client".equals(receiverRole)) {
            return "cash_in";
        } else if ("client".equals(senderRole) && "agent".equals(receiverRole)) {
            return "cash_out";
        } else {
            // Pour les autres cas, utiliser la clé universelle
            return senderRole.toLowerCase() + "_to_" + receiverRole.toLowerCase();
        }
    }

    private FeeConfiguration getDefaultConfigForType(String typeFrais) {
        FeeConfiguration config = new FeeConfiguration();
        config.setTypeFrais(typeFrais);

        // Valeurs par défaut selon le type
        switch (typeFrais) {
            case "cash_in", "cash_out" -> {
                config.setPartPlateforme(BigDecimal.valueOf(70.00));
                config.setPartAgent(BigDecimal.valueOf(30.00));
            }
            default -> {
                config.setPartPlateforme(BigDecimal.valueOf(100.00));
                config.setPartAgent(BigDecimal.valueOf(0.00));
            }
        }

        return config;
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
     * Récupère la configuration des frais universels depuis la BD
     */
    public Map<String, BigDecimal> getUniversalFeePercentages() {
        try {
            List<FeeConfiguration> universalFees = feeConfigurationRepository.findByCategorie("universel");

            if (!universalFees.isEmpty()) {
                Map<String, BigDecimal> result = universalFees.stream()
                        .collect(Collectors.toMap(
                                FeeConfiguration::getTypeFrais,
                                FeeConfiguration::getPourcentage
                        ));

                log.debug("📊 Frais universels récupérés depuis BD: {} configurations", result.size());
                return result;
            }
        } catch (Exception e) {
            log.warn("⚠️ Erreur récupération frais universels BD: {}", e.getMessage());
        }

        // Fallback avec HashMap au lieu de Map.of()
        Map<String, BigDecimal> fallback = new HashMap<>();
        fallback.put("client_to_client", BigDecimal.valueOf(1.0));
        fallback.put("agent_to_agent", BigDecimal.valueOf(1.0));
        fallback.put("marchand_to_marchand", BigDecimal.valueOf(0.5));
        fallback.put("client_to_marchand", BigDecimal.valueOf(0.5));
        fallback.put("agent_to_marchand", BigDecimal.valueOf(0.5));
        fallback.put("client_to_agent", BigDecimal.valueOf(1.5));
        fallback.put("agent_to_client", BigDecimal.valueOf(1.0));
        fallback.put("marchand_to_client", BigDecimal.valueOf(1.0));
        fallback.put("marchand_to_agent", BigDecimal.valueOf(1.5));

        return fallback;
    }

    /**
     * Met à jour un frais universel en BD
     */
    public void updateUniversalFeePercentage(String feeKey, BigDecimal newPercentage) {
        FeeConfiguration config = feeConfigurationRepository.findByTypeFraisAndCategorie(feeKey, "universel")
                .orElseThrow(() -> new IllegalArgumentException("Clé de frais universel non valide: " + feeKey));

        config.setPourcentage(newPercentage);
        config.setDateUpdate(LocalDateTime.now());
        feeConfigurationRepository.save(config);

        log.info("🔄 Pourcentage frais universel mis à jour en BD: {} = {}%", feeKey, newPercentage);
        evictFeeCache();
    }

    /**
     * Méthodes pour la gestion des configurations de frais standards
     */
    public List<FeeConfiguration> getAllFeeConfigurations() {
        return feeConfigurationRepository.findAll();
    }

    public FeeConfiguration getFeeConfigurationById(Long idFrais) {
        return feeConfigurationRepository.findById(idFrais)
                .orElseThrow(() -> new FeeConfigurationNotFoundException(
                        "Configuration de frais non trouvée pour l'ID: " + idFrais));
    }

    public FeeConfiguration updateFeeConfiguration(Long idFrais, FeeConfiguration updatedConfig) {
        FeeConfiguration existingConfig = getFeeConfigurationById(idFrais);

        // Mettre à jour les champs modifiables
        if (updatedConfig.getPourcentage() != null) {
            existingConfig.setPourcentage(updatedConfig.getPourcentage());
        }
        if (updatedConfig.getMontantFixe() != null) {
            existingConfig.setMontantFixe(updatedConfig.getMontantFixe());
        }
        if (updatedConfig.getMinMontant() != null) {
            existingConfig.setMinMontant(updatedConfig.getMinMontant());
        }
        if (updatedConfig.getMaxMontant() != null) {
            existingConfig.setMaxMontant(updatedConfig.getMaxMontant());
        }
        if (updatedConfig.getPartPlateforme() != null) {
            existingConfig.setPartPlateforme(updatedConfig.getPartPlateforme());
        }
        if (updatedConfig.getPartAgent() != null) {
            existingConfig.setPartAgent(updatedConfig.getPartAgent());
        }
        if (updatedConfig.getBeneficiaire() != null) {
            existingConfig.setBeneficiaire(updatedConfig.getBeneficiaire());
        }

        FeeConfiguration savedConfig = feeConfigurationRepository.save(existingConfig);
        log.info("✅ Configuration de frais mise à jour: ID {}", idFrais);

        return savedConfig;
    }

    public void adjustFeesBasedOnVolume(String typeFrais, BigDecimal dailyVolume) {
        Optional<FeeConfiguration> configOpt = feeConfigurationRepository.findByTypeFrais(typeFrais);

        if (configOpt.isPresent()) {
            FeeConfiguration config = configOpt.get();

            // Logique d'ajustement basée sur le volume
            if (dailyVolume.compareTo(BigDecimal.valueOf(1000000)) > 0) {
                // Volume élevé: réduire les frais de 10%
                BigDecimal currentPercentage = config.getPourcentage();
                if (currentPercentage != null) {
                    BigDecimal newPercentage = currentPercentage.multiply(BigDecimal.valueOf(0.9));
                    config.setPourcentage(newPercentage);
                    feeConfigurationRepository.save(config);
                    log.info("📉 Frais réduits de 10% pour {} (volume élevé: {} BIF)", typeFrais, dailyVolume);
                }
            } else if (dailyVolume.compareTo(BigDecimal.valueOf(100000)) < 0) {
                // Volume faible: augmenter les frais de 10%
                BigDecimal currentPercentage = config.getPourcentage();
                if (currentPercentage != null) {
                    BigDecimal newPercentage = currentPercentage.multiply(BigDecimal.valueOf(1.1));
                    config.setPourcentage(newPercentage);
                    feeConfigurationRepository.save(config);
                    log.info("📈 Frais augmentés de 10% pour {} (volume faible: {} BIF)", typeFrais, dailyVolume);
                }
            } else {
                log.info("📊 Volume normal pour {}: {} BIF - pas d'ajustement nécessaire", typeFrais, dailyVolume);
            }
        } else {
            throw new FeeConfigurationNotFoundException("Configuration non trouvée pour le type: " + typeFrais);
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