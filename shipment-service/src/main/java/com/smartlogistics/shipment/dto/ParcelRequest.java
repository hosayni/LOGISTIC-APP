package com.smartlogistics.shipment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record ParcelRequest(
        @NotNull(message = "Le poids est obligatoire")
        @Positive(message = "Le poids doit être strictement positif")
        Double weightKg,

        @Positive(message = "Le volume doit être strictement positif")
        Double volumeM3,

        boolean fragile,

        @Positive(message = "La longueur doit être strictement positive")
        BigDecimal lengthCm,

        @Positive(message = "La largeur doit être strictement positive")
        BigDecimal widthCm,

        @Positive(message = "La hauteur doit être strictement positive")
        BigDecimal heightCm,

        @Positive(message = "Le diviseur volumétrique doit être positif")
        Integer volumetricDivisor
) {
    public ParcelRequest(Double weightKg, Double volumeM3, boolean fragile) {
        this(weightKg, volumeM3, fragile, null, null, null, null);
    }
}
