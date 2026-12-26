package com.smartlogistics.shipment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CodUpdateRequest(
        @NotNull(message = "Le montant COD est obligatoire")
        @Positive(message = "Le montant COD doit être strictement positif")
        BigDecimal codAmount
) {
}
