package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.DriverStatus;

import java.time.Instant;
import java.time.LocalDate;

public record DriverResponse(
        Long id,
        Long userId,
        String fullName,
        String email,
        String phone,
        String licenseNumber,
        String licenseCategory,
        String licenseClasses,
        LocalDate licenseExpiryDate,
        boolean licenseExpired,
        Integer maxDailyDrivingMinutes,
        Integer usedDrivingMinutesToday,
        Integer remainingDrivingMinutes,
        DriverStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
