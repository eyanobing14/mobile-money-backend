// [file name]: DynamicFeeService.java
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.entity.FeeConfiguration;
import com.mobilemoney.walletservice.repository.FeeConfigurationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DynamicFeeService {

    private final FeeConfigurationRepository feeConfigurationRepository;

    // Frais par défaut s'il n'y a pas de configuration
    private static final BigDecimal DEFAULT_CASH_IN_PERCENTAGE = BigDecimal.valueOf(1.0); // 1%
    private static final BigDecimal DEFAULT_CASH_OUT_PERCENTAGE = BigDecimal.valueOf(1.5); // 1.5%
    private static final BigDecimal DEFAULT_TRANSFER_PERCENTAGE = BigDecimal.valueOf(0.5); // 0.5%
    private static final BigDecimal DEFAULT_PAYMENT_PERCENTAGE = BigDecimal.valueOf(0.3); // 0.3%

    public FeeConfiguration getOrCreateFeeConfiguration(String typeFrais, BigDecimal montant) {
        Optional<FeeConfiguration> existingConfig = feeConfigurationRepository
                .findApplicableFee(typeFrais, montant);

        if (existingConfig.isPresent()) {
            return existingConfig.get();
        }

        // Créer une configuration par défaut si aucune n'existe
        return createDefaultFeeConfiguration(typeFrais);
    }

    private FeeConfiguration createDefaultFeeConfiguration(String typeFrais) {
        FeeConfiguration config = new FeeConfiguration();
        config.setTypeFrais(typeFrais);
        config.setBeneficiaire("plateforme");
        config.setPartPlateforme(BigDecimal.valueOf(70.00));
        config.setPartAgent(BigDecimal.valueOf(30.00));

        switch (typeFrais) {
            case "cash_in":
                config.setPourcentage(DEFAULT_CASH_IN_PERCENTAGE);
                config.setMontantFixe(BigDecimal.valueOf(100.00));
                config.setMinMontant(BigDecimal.valueOf(1000.00));
                config.setMaxMontant(BigDecimal.valueOf(500000.00));
                break;
            case "cash_out":
                config.setPourcentage(DEFAULT_CASH_OUT_PERCENTAGE);
                config.setMontantFixe(BigDecimal.valueOf(200.00));
                config.setMinMontant(BigDecimal.valueOf(1000.00));
                config.setMaxMontant(BigDecimal.valueOf(300000.00));
                break;
            case "transfert":
                config.setPourcentage(DEFAULT_TRANSFER_PERCENTAGE);
                config.setMontantFixe(BigDecimal.valueOf(50.00));
                config.setMinMontant(BigDecimal.valueOf(100.00));
                config.setMaxMontant(BigDecimal.valueOf(1000000.00));
                break;
            case "paiement_marchand":
                config.setPourcentage(DEFAULT_PAYMENT_PERCENTAGE);
                config.setMontantFixe(BigDecimal.valueOf(25.00));
                config.setMinMontant(BigDecimal.valueOf(100.00));
                config.setMaxMontant(BigDecimal.valueOf(500000.00));
                break;
            default:
                throw new IllegalArgumentException("Type de frais non supporté: " + typeFrais);
        }

        return feeConfigurationRepository.save(config);
    }

    public void adjustFeesBasedOnVolume(String typeFrais, BigDecimal dailyVolume) {
        Optional<FeeConfiguration> configOpt = feeConfigurationRepository.findByTypeFrais(typeFrais);

        if (configOpt.isPresent()) {
            FeeConfiguration config = configOpt.get();

            // Réduire les frais si le volume est élevé (promotion)
            if (dailyVolume.compareTo(BigDecimal.valueOf(10000000)) > 0) { // 10M BIF
                reduceFeesForHighVolume(config);
            }
            // Augmenter les frais si le volume est faible
            else if (dailyVolume.compareTo(BigDecimal.valueOf(1000000)) < 0) { // 1M BIF
                increaseFeesForLowVolume(config);
            }

            feeConfigurationRepository.save(config);
            log.info("🔄 Frais ajustés pour {}: volume={} BIF, nouveau pourcentage={}%",
                    typeFrais, dailyVolume, config.getPourcentage());
        }
    }

    private void reduceFeesForHighVolume(FeeConfiguration config) {
        BigDecimal currentPercentage = config.getPourcentage();
        if (currentPercentage != null && currentPercentage.compareTo(BigDecimal.valueOf(0.1)) > 0) {
            // Réduction de 10%
            BigDecimal newPercentage = currentPercentage.multiply(BigDecimal.valueOf(0.9))
                    .setScale(2, RoundingMode.HALF_UP);
            config.setPourcentage(newPercentage);
        }
    }

    private void increaseFeesForLowVolume(FeeConfiguration config) {
        BigDecimal currentPercentage = config.getPourcentage();
        if (currentPercentage != null && currentPercentage.compareTo(BigDecimal.valueOf(5.0)) < 0) {
            // Augmentation de 10%
            BigDecimal newPercentage = currentPercentage.multiply(BigDecimal.valueOf(1.1))
                    .setScale(2, RoundingMode.HALF_UP);
            config.setPourcentage(newPercentage);
        }
    }

    // Tâche planifiée pour ajuster les frais quotidiennement
    @Scheduled(cron = "0 0 2 * * ?") // 2h du matin tous les jours
    public void dailyFeeAdjustment() {
        log.info("🔧 Ajustement quotidien des frais...");

        // Récupérer les volumes de la veille (simulé)
        BigDecimal cashInVolume = BigDecimal.valueOf(5000000); // 5M BIF
        BigDecimal cashOutVolume = BigDecimal.valueOf(3000000); // 3M BIF
        BigDecimal transferVolume = BigDecimal.valueOf(8000000); // 8M BIF
        BigDecimal paymentVolume = BigDecimal.valueOf(2000000); // 2M BIF

        // Ajuster les frais selon les volumes
        adjustFeesBasedOnVolume("cash_in", cashInVolume);
        adjustFeesBasedOnVolume("cash_out", cashOutVolume);
        adjustFeesBasedOnVolume("transfert", transferVolume);
        adjustFeesBasedOnVolume("paiement_marchand", paymentVolume);
    }

    public List<FeeConfiguration> getAllFeeConfigurations() {
        return feeConfigurationRepository.findAll();
    }

    public FeeConfiguration updateFeeConfiguration(Long idFrais, FeeConfiguration updatedConfig) {
        FeeConfiguration existingConfig = feeConfigurationRepository.findById(idFrais)
                .orElseThrow(() -> new IllegalArgumentException("Configuration de frais non trouvée"));

        // Validation: la somme des parts doit être 100%
        if (updatedConfig.getPartPlateforme().add(updatedConfig.getPartAgent())
                .compareTo(BigDecimal.valueOf(100.00)) != 0) {
            throw new IllegalArgumentException("La somme des parts plateforme et agent doit être 100%");
        }

        existingConfig.setPourcentage(updatedConfig.getPourcentage());
        existingConfig.setMontantFixe(updatedConfig.getMontantFixe());
        existingConfig.setMinMontant(updatedConfig.getMinMontant());
        existingConfig.setMaxMontant(updatedConfig.getMaxMontant());
        existingConfig.setPartPlateforme(updatedConfig.getPartPlateforme());
        existingConfig.setPartAgent(updatedConfig.getPartAgent());

        return feeConfigurationRepository.save(existingConfig);
    }
}