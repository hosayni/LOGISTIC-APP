package com.smartlogistics.driver.dto;

import jakarta.validation.constraints.NotNull;

public record RouteStopInput(
        @NotNull(message = "shipmentId est obligatoire")
        Long shipmentId,
        @NotNull(message = "lat est obligatoire")
        Double lat,
        @NotNull(message = "lng est obligatoire")
        Double lng,
        Double weightKg
) {
}
