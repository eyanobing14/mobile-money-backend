package com.mobilemoney.userservice.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "super_admins")
@Data
public class SuperAdmin {
    @Id
    @Column(name = "id_super_admin")
    private Long idSuperAdmin;

    @OneToOne
    @MapsId
    @JoinColumn(name = "id_super_admin")
    private User user;

    @Column(name = "global_access")
    private Boolean globalAccess = true;
}