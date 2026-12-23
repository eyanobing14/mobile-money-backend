// [file name]: AgentCommission.java
package com.mobilemoney.walletservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "commissions_agents")
@Getter
@Setter
public class AgentCommission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_commission")
    private Long idCommission;

    @Column(name = "id_transaction")
    private Long idTransaction;

    @Column(name = "id_agent")
    private Long idAgent;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @Column(name = "date_attribution")
    private LocalDateTime dateAttribution = LocalDateTime.now();

    @Column(length = 10)
    private String status = "pending";
}