package com.mobilemoney.userservice.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Entity
@Table(name = "agents")
@Getter
@Setter
public class Agent {
    @Id
    @Column(name = "id_agent")
    private Long idAgent;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id_agent")
    @JsonIgnore  // 🆕 AJOUTER
    private User user;

    @Column(name = "code_agent", unique = true, nullable = false, length = 10)
    private String codeAgent;

    @Column(length = 100)
    private String location;

    @Column(name = "total_commission_earned", precision = 15, scale = 2)
    private BigDecimal totalCommissionEarned = BigDecimal.ZERO;

    @Column(length = 20)
    private String status = "active";

    // 🆕 toString() MANUEL pour éviter la récursion
    @Override
    public String toString() {
        return "Agent{" +
                "idAgent=" + idAgent +
                ", codeAgent='" + codeAgent + '\'' +
                ", location='" + location + '\'' +
                ", totalCommissionEarned=" + totalCommissionEarned +
                ", status='" + status + '\'' +
                '}';
    }
}