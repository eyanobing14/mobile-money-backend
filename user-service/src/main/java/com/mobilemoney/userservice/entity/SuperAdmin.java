package com.mobilemoney.userservice.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "super_admins")
@Getter
@Setter
public class SuperAdmin {
    @Id
    @Column(name = "id_super_admin")
    private Long idSuperAdmin;

//    @OneToOne
//    @MapsId
//    @JoinColumn(name = "id_super_admin")
//    @JsonIgnore  // 🆕 AJOUTER
//    private User user;

    @Column(name = "global_access")
    private Boolean globalAccess = true;

    // 🆕 toString() MANUEL pour éviter la récursion
    @Override
    public String toString() {
        return "SuperAdmin{" +
                "idSuperAdmin=" + idSuperAdmin +
                ", globalAccess=" + globalAccess +
                '}';
    }
}