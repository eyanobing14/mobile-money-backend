// UserProfileResponse.java
package com.mobilemoney.userservice.dto;

import java.time.LocalDateTime;

public record UserProfileResponse(
        Long idUser,
        String phone,
        String username,
        String email,
        String role,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        // ✅ - Pour usage interne seulement
        String pinHash
) {}