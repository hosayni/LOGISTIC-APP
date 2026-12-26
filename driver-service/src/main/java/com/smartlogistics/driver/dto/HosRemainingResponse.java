package com.smartlogistics.driver.dto;

public record HosRemainingResponse(
        Long driverId,
        String driverName,
        int maxDailyDrivingMinutes,
        int usedDrivingMinutesToday,
        int remainingMinutes
) {
}
