package com.mobilemoney.walletservice.dto;
import java.time.LocalDateTime;

public record UserProfileResponse(
        Long idUser,
        String phone,
        String username,
        String email,
        String role,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime lastLogin,
        ClientInfo client,
        MarchandInfo marchand,
        AgentInfo agent,
        AdminInfo admin,
        SuperAdminInfo superAdmin
) {}