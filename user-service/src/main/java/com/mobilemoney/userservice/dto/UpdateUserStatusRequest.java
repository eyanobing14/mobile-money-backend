// UpdateUserStatusRequest.java
package com.mobilemoney.userservice.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(
        @NotNull(message = "Le statut est obligatoire")
        Boolean isActive
) {}