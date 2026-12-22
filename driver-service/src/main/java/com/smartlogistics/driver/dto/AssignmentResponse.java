package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.AssignmentStatus;

import java.time.Instant;

public record AssignmentResponse(
        Long id,
        Long driverId,
        Long vehicleId,
        Long shipmentId,
        AssignmentStatus status,
        String notes,
        Instant assignedAt,
        Instant completedAt
) {
}
