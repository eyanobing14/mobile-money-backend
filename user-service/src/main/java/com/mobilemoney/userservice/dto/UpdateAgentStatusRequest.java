// UpdateAgentStatusRequest.java - NOUVEAU
package com.mobilemoney.userservice.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateAgentStatusRequest(
        @NotNull(message = "Le statut est obligatoire")
        String status
) {}