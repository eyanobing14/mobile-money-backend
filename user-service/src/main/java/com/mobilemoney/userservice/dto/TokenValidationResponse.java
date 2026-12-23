package com.mobilemoney.userservice.dto;

import java.time.LocalDateTime;

public record TokenValidationResponse(
        boolean valid,
        Long userId,
        String role,
        String username,
        String email,
        Boolean isActive,
        String message,
        LocalDateTime timestamp
) {}