package com.mobilemoney.authservice.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshRequest(
        @NotBlank(message = "Le refresh token est requis")
        String refresh_token,

        @NotBlank(message = "Le credential est requis")
        String credential
) {}