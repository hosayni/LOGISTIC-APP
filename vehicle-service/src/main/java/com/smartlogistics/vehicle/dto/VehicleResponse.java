package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.VehicleStatus;
import com.smartlogistics.vehicle.entity.VehicleType;

import java.time.Instant;

public record VehicleResponse(
        Long id,
        String licensePlate,
        VehicleType type,
        Double maxWeightKg,
        Double maxVolumeM3,
        VehicleStatus status,
        Instant createdAt
) {
}
