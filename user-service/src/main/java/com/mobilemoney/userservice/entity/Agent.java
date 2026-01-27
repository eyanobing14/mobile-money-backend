// Agent.java
package com.mobilemoney.userservice.entity;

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

    @Column(name = "code_agent", unique = true, nullable = false, length = 10)
    private String codeAgent;

    @Column(length = 100)
    private String location;

    @Column(name = "total_commission_earned", precision = 15, scale = 2)
    private BigDecimal totalCommissionEarned = BigDecimal.ZERO;

    @Column(length = 20)
    private String status = "active";
}