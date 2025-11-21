// [file name]: FeeConfigurationRepository.java
package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.FeeConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FeeConfigurationRepository extends JpaRepository<FeeConfiguration, Long> {

    Optional<FeeConfiguration> findByTypeFrais(String typeFrais);

    @Query("SELECT f FROM FeeConfiguration f WHERE f.typeFrais = :typeFrais " +
            "AND (:montant IS NULL OR (:montant >= f.minMontant AND :montant <= f.maxMontant))")
    Optional<FeeConfiguration> findApplicableFee(@Param("typeFrais") String typeFrais,
                                                 @Param("montant") java.math.BigDecimal montant);

    boolean existsByTypeFrais(String typeFrais);

    // NOUVELLES METHODES POUR LES FRAIS UNIVERSELS
    Optional<FeeConfiguration> findByTypeFraisAndCategorie(String typeFrais, String categorie);

    List<FeeConfiguration> findByCategorie(String categorie);

    boolean existsByTypeFraisAndCategorie(String typeFrais, String categorie);
}