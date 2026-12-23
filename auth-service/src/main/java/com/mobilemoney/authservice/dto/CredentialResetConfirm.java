package com.mobilemoney.authservice.dto;

import jakarta.validation.constraints.NotBlank;

public record CredentialResetConfirm(
        @NotBlank(message = "Le nouveau credential est requis")
        String newCredential
) {}