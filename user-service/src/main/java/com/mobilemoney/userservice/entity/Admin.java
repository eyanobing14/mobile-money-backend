package com.mobilemoney.userservice.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "admins")
@Data
public class Admin {
    @Id
    @Column(name = "id_admin")
    private Long idAdmin;

    @OneToOne
    @MapsId
    @JoinColumn(name = "id_admin")
    private User user;

    @Column(length = 50)
    private String region;

    @Column(length = 50)
    private String zone;
}