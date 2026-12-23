package com.mobilemoney.userservice.dto;

import java.time.LocalDateTime;

public record MarchandProfileResponse(
        Long idUser,
        String phone,
        String username,
        String email,
        String role,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime lastLogin,
        String codeMarchand,
        String businessName
) {}