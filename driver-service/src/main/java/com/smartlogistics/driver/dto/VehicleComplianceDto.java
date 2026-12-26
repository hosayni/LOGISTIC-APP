package com.smartlogistics.driver.dto;

public record VehicleComplianceDto(
        Long vehicleId,
        boolean compliant,
        String reason
) {
}
