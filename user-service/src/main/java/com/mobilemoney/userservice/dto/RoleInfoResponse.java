// RoleInfoResponse.java - NOUVEAU pour les services externes
package com.mobilemoney.userservice.dto;

public record RoleInfoResponse(
        Long idUser,
        String phone,
        String username,
        String role,
        Boolean isActive
) {}