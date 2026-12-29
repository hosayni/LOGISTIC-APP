package com.smartlogistics.shipment.dto;

import jakarta.validation.constraints.NotBlank;

public record RmaCreateRequest(
        @NotBlank(message = "Le motif du retour RMA est obligatoire")
        @jakarta.validation.constraints.Size(max = 500) String reason,
        java.util.List<@jakarta.validation.constraints.Positive @jakarta.validation.constraints.NotNull Long> parcelIds
) {
}
