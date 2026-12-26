package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.WorkOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record WorkOrderResponse(
        Long id,
        Long vehicleId,
        Long scheduleId,
        WorkOrderStatus status,
        Double dueAtOdometer,
        LocalDate dueAtDate,
        BigDecimal partsCost,
        BigDecimal laborCost,
        Instant createdAt
) {
}
