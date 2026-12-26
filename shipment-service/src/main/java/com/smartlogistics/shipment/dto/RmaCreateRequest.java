package com.smartlogistics.shipment.dto;

import jakarta.validation.constraints.NotBlank;

public record RmaCreateRequest(
        @NotBlank(message = "Le motif du retour RMA est obligatoire")
        String reason
) {
}
