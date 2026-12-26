package com.smartlogistics.vehicle.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FuelLogRequest(
        @NotNull(message = "Le kilométrage est obligatoire")
        @PositiveOrZero(message = "Le kilométrage doit être positif ou nul")
        Double odometerKm,

        @NotNull(message = "Le volume en litres est obligatoire")
        @DecimalMin(value = "0.01", message = "Le volume doit être strictement positif")
        BigDecimal liters,

        @NotNull(message = "Le coût total est obligatoire")
        @DecimalMin(value = "0.00", message = "Le coût doit être positif ou nul")
        BigDecimal totalCost,

        boolean fullTankFlag,

        @NotNull(message = "La date du plein est obligatoire")
        LocalDate filledAt
) {
}
