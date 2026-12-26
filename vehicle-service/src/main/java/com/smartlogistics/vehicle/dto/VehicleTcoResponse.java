package com.smartlogistics.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record VehicleTcoResponse(
        Long vehicleId,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal totalFuelCost,
        BigDecimal totalMaintenanceCost,
        BigDecimal totalCost,
        Double distanceKm,
        BigDecimal costPerKm,
        BigDecimal litersPer100Km
) {
}
