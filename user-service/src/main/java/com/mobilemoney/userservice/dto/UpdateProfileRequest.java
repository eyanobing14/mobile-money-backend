// UpdateProfileRequest.java
package com.mobilemoney.userservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Pattern(regexp = "^\\+?[0-9\\s\\-]+$", message = "Format de téléphone invalide")
        String phone,

        @Size(min = 3, max = 50, message = "Le username doit contenir entre 3 et 50 caractères")
        String username,

        @Email(message = "Format d'email invalide")
        String email,

        // Champs métier optionnels
        String codeClient,
        String codeMarchand,
        String businessName,
        String codeAgent,
        String location
) {}