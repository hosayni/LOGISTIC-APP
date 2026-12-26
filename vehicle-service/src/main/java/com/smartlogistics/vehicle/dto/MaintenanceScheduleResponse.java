package com.smartlogistics.vehicle.dto;

import java.time.Instant;
import java.time.LocalDate;

public record MaintenanceScheduleResponse(
        Long id,
        Long vehicleId,
        String taskType,
        Double distanceIntervalKm,
        Integer dateIntervalDays,
        Double lastTriggeredOdometerKm,
        LocalDate lastTriggeredDate,
        boolean active,
        Instant createdAt
) {
}
