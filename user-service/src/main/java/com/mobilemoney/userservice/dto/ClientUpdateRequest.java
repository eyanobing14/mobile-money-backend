package com.mobilemoney.userservice.dto;

public record ClientUpdateRequest(
        String phone, String username, String email, String codeClient
) {}
