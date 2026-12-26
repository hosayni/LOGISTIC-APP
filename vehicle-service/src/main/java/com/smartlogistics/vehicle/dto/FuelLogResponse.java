package com.smartlogistics.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FuelLogResponse(
        Long id,
        Long vehicleId,
        Double odometerKm,
        BigDecimal liters,
        BigDecimal totalCost,
        boolean fullTankFlag,
        LocalDate filledAt
) {
}
