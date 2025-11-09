package com.mobilemoney.userservice.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "marchands")
@Data
public class Marchand {
    @Id
    @Column(name = "id_marchand")
    private Long idMarchand;

    @OneToOne
    @MapsId
    @JoinColumn(name = "id_marchand")
    private User user;

    @Column(name = "code_marchand", unique = true, nullable = false, length = 10)
    private String codeMarchand;

    @Column(name = "business_name", nullable = false, length = 100)
    private String businessName;
}