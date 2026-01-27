package com.mobilemoney.userservice.dto;

public record MarchandUpdateRequest(
        String phone, String username, String email, String codeMarchand, String businessName
) {}