package com.mobilemoney.authservice.dto;

public record ErrorResponse(
        String error,
        String message,
        String timestamp
) {}