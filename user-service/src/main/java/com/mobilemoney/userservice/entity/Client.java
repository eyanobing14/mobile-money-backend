package com.mobilemoney.userservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "clients")
@Getter
@Setter
public class Client {
    @Id
    @Column(name = "id_client")
    private Long idClient;

    @OneToOne
    @MapsId
    @JoinColumn(name = "id_client")
    private User user;

    @Column(name = "code_client", unique = true, nullable = false, length = 10)
    private String codeClient;

    // 🆕 toString() MANUEL pour éviter la récursion
    @Override
    public String toString() {
        return "Client{" +
                "idClient=" + idClient +
                ", codeClient='" + codeClient + '\'' +
                '}';
    }
}