package com.mobilemoney.authservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record PasswordResetRequest(
        @NotBlank(message = "L'email est requis")
        @Email(message = "Format d'email invalide")
        String email
) {}