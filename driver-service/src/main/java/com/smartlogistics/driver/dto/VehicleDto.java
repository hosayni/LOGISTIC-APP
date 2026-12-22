package com.smartlogistics.driver.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VehicleDto(
        Long id,
        String plateNumber,
        String registrationNumber,
        String brand,
        String model,
        String type,
        Double maxWeightKg,
        Double maxVolumeM3,
        String status
) {
    public boolean isAvailable() {
        return "AVAILABLE".equalsIgnoreCase(status);
    }
}
