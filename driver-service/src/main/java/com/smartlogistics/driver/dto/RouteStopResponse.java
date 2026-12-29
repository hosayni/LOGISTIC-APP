package com.smartlogistics.driver.dto;

import java.time.Instant;

public record RouteStopResponse(
        Long id,
        Long routePlanId,
        Long driverId,
        Long vehicleId,
        Long shipmentId,
        Integer sequenceOrder,
        Double lat,
        Double lng,
        Double weightKg,
        Instant plannedArrival
) {
}
