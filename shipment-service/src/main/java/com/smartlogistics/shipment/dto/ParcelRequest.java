package com.smartlogistics.shipment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ParcelRequest(
        @NotNull(message = "Le poids est obligatoire")
        @Positive(message = "Le poids doit être strictement positif")
        Double weightKg,

        @NotNull(message = "Le volume est obligatoire")
        @Positive(message = "Le volume doit être strictement positif")
        Double volumeM3,

        boolean fragile
) {
}
