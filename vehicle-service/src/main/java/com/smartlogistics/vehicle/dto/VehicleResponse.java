package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.LicenseClass;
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
        Instant createdAt,
        String vin,
        Double currentOdometerKm,
        Double maxPayloadKg,
        Double cargoVolumeM3,
        Double heightMeters,
        LicenseClass requiredLicenseClass,
        String capabilities
) {
}
