// [file name]: DynamicFeeService.java
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.entity.FeeConfiguration;
import com.mobilemoney.walletservice.repository.FeeConfigurationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DynamicFeeService {

    private final FeeConfigurationRepository feeConfigurationRepository;

    public List<FeeConfiguration> getAllFeeConfigurations() {
        return feeConfigurationRepository.findAll();
    }

    public FeeConfiguration getFeeConfigurationById(Long idFrais) {
        return feeConfigurationRepository.findById(idFrais)
                .orElseThrow(() -> new FeeCalculationService.FeeConfigurationNotFoundException(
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
            }
        }
    }
}