package com.smartlogistics.vehicle.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record OdometerUpdateRequest(
        @NotNull(message = "Le nouveau kilométrage est obligatoire")
        @PositiveOrZero(message = "Le kilométrage doit être positif ou nul")
        Double newOdometerKm
) {
}
