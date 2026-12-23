package com.mobilemoney.authservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PasswordResetVerify(
        @NotBlank(message = "L'OTP est requis")
        @Pattern(regexp = "^[0-9]{6}$", message = "L'OTP doit contenir 6 chiffres")
        String otp
) {}