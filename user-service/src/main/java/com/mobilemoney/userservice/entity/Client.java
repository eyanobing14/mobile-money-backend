// Client.java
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

    @Column(name = "code_client", unique = true, nullable = false, length = 10)
    private String codeClient;
}