package com.mobilemoney.userservice.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "clients")
@Data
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
}