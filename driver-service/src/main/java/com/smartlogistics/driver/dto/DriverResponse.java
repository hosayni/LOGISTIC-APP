package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.DriverStatus;

import java.time.Instant;

public record DriverResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        String licenseNumber,
        String licenseCategory,
        DriverStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
