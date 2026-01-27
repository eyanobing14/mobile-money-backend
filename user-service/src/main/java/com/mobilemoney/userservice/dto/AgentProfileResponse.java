package com.mobilemoney.userservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AgentProfileResponse(
        Long idUser,
        String phone,
        String username,
        String email,
        String role,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime lastLogin,
        String codeAgent,
        String location,
        BigDecimal totalCommissionEarned,
        String status
) {}