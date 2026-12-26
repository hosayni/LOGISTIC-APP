package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.RoutePlanStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record RoutePlanResponse(
        Long planId,
        LocalDate planDate,
        RoutePlanStatus status,
        Double totalDistanceKm,
        Integer totalDurationMinutes,
        String distanceSource,
        Instant createdAt,
        List<RouteStopResponse> stops
) {
}
