package com.mobilemoney.userservice.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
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

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id_client")
    @JsonIgnore  // 🆕 IMPORTANT : Évite la récursion JSON
    private User user;

    @Column(name = "code_client", unique = true, nullable = false, length = 10)
    private String codeClient;

    @Override
    public String toString() {
        return "Client{" +
                "idClient=" + idClient +
                ", codeClient='" + codeClient + '\'' +
                '}';
    }
}