package com.mobilemoney.userservice.dto;

import jakarta.validation.constraints.NotNull;

public record ToggleStatusRequest(
        @NotNull(message = "Le statut est obligatoire")
        Boolean isActive
) {}