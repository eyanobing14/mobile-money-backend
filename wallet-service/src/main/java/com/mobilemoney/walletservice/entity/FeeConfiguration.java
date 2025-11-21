package com.mobilemoney.walletservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "frais_configurations")
@Getter
@Setter
public class FeeConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_frais")
    private Long idFrais;

    @Column(name = "type_frais", nullable = false, length = 50)
    private String typeFrais; // Pas de contrainte CHECK

    @Column(precision = 5, scale = 2)
    private BigDecimal pourcentage;

    @Column(name = "montant_fixe", precision = 15, scale = 2)
    private BigDecimal montantFixe;

    @Column(name = "min_montant", precision = 15, scale = 2)
    private BigDecimal minMontant;

    @Column(name = "max_montant", precision = 15, scale = 2)
    private BigDecimal maxMontant;

    @Column(nullable = false, length = 20)
    private String beneficiaire;

    @Column(name = "part_plateforme", precision = 5, scale = 2)
    private BigDecimal partPlateforme = BigDecimal.valueOf(70.00);

    @Column(name = "part_agent", precision = 5, scale = 2)
    private BigDecimal partAgent = BigDecimal.valueOf(30.00);

    @Column(name = "categorie", length = 20)
    private String categorie = "standard";

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate = LocalDateTime.now();
}