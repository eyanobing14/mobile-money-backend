package com.mobilemoney.authservice.dto;

public record TokenResponse(
        String access_token,
        String refresh_token,
        String token_type,
        long expires_in,
        long refresh_expires_in,
        UserResponse user
) {}