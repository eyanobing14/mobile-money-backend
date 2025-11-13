package com.mobilemoney.userservice.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "admins")
@Getter
@Setter
public class Admin {
    @Id
    @Column(name = "id_admin")
    private Long idAdmin;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id_admin")
    @JsonIgnore  // 🆕 AJOUTER
    private User user;

    @Column(length = 50)
    private String region;

    @Column(length = 50)
    private String zone;

    // 🆕 toString() MANUEL pour éviter la récursion
    @Override
    public String toString() {
        return "Admin{" +
                "idAdmin=" + idAdmin +
                ", region='" + region + '\'' +
                ", zone='" + zone + '\'' +
                '}';
    }
}