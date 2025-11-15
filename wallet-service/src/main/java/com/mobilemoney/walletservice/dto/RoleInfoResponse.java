package com.mobilemoney.walletservice.dto;

public record RoleInfoResponse(
        Long idUser,
        String phone,
        String username,
        String role,
        Boolean isActive
) {}