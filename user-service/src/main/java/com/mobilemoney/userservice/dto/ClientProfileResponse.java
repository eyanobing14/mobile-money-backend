package com.mobilemoney.userservice.dto;

import java.time.LocalDateTime;

public record ClientProfileResponse(
        Long idUser,
        String phone,
        String username,
        String email,
        String role,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime lastLogin,
        String codeClient
) {}