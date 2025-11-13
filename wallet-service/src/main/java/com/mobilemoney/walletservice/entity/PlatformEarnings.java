// [file name]: PlatformEarnings.java
package com.mobilemoney.walletservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "plateform_earnings")
@Getter
@Setter
public class PlatformEarnings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_earning")
    private Long idEarning;

    @Column(name = "id_transaction")
    private Long idTransaction;

    @Column(name = "type_earning", nullable = false, length = 30)
    private String typeEarning;

    @Column(name = "montant_earning", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantEarning;

    private String description;

    @Column(name = "date_earning")
    private LocalDateTime dateEarning = LocalDateTime.now();

    @Column(length = 20)
    private String statut = "credited";
}