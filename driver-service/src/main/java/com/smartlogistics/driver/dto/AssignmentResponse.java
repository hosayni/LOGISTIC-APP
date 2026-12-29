package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.AssignmentStatus;

import java.time.Instant;

public record AssignmentResponse(
        Long id,
        Long driverId,
        Long vehicleId,
        Long shipmentId,
        Long routePlanId,
        Integer stopNumber,
        String originHub,
        String destinationHub,
        String idempotencyKey,
        AssignmentStatus status,
        String notes,
        Integer attemptCount,
        Instant assignedAt,
        Instant completedAt
) {
}
