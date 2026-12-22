package com.smartlogistics.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MaintenanceLogResponse(
        Long id,
        Long vehicleId,
        LocalDate date,
        String description,
        BigDecimal cost
) {
}
