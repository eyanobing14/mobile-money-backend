package com.mobilemoney.userservice.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "marchands")
@Getter
@Setter
public class Marchand {
    @Id
    @Column(name = "id_marchand")
    private Long idMarchand;

    @OneToOne
    @MapsId
    @JoinColumn(name = "id_marchand")
    @JsonIgnore  // 🆕 AJOUTER
    private User user;

    @Column(name = "code_marchand", unique = true, nullable = false, length = 10)
    private String codeMarchand;

    @Column(name = "business_name", nullable = false, length = 100)
    private String businessName;

    // 🆕 toString() MANUEL pour éviter la récursion
    @Override
    public String toString() {
        return "Marchand{" +
                "idMarchand=" + idMarchand +
                ", codeMarchand='" + codeMarchand + '\'' +
                ", businessName='" + businessName + '\'' +
                '}';
    }
}