package com.smartlogistics.client.dto;

import jakarta.validation.constraints.NotNull;

public record UserStatusUpdateRequest(
        @NotNull(message = "Le statut actif est obligatoire")
        Boolean active
) {
}
