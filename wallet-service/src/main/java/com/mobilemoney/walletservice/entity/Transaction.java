package com.mobilemoney.walletservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "transactions")
@Getter
@Setter
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_transaction")
    private Long idTransaction;

    @Column(name = "id_sender")
    private Long idSender;

    @Column(name = "id_receiver")
    private Long idReceiver;

    @Column(nullable = false, length = 20)
    private String type;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @Column(precision = 15, scale = 2)
    private BigDecimal frais = BigDecimal.ZERO;

    @Column(name = "commission_agent", precision = 15, scale = 2)
    private BigDecimal commissionAgent = BigDecimal.ZERO;

    @Column(name = "part_plateforme", precision = 15, scale = 2)
    private BigDecimal partPlateforme = BigDecimal.ZERO;

    @Column(nullable = false)
    private LocalDateTime date = LocalDateTime.now();

    @Column(nullable = false, length = 20)
    private String status = "pending";

    @Column(name = "id_agent_implique")
    private Long idAgentImplique;

    private String description;
}