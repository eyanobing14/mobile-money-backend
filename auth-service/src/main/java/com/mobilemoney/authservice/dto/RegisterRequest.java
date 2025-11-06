package com.mobilemoney.authservice.dto;

public record RegisterRequest(
        String phone,
        String username,
        String email,
        String role,
        String pin,
        String password
) {}