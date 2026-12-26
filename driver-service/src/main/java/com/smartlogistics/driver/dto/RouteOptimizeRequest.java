package com.smartlogistics.driver.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.time.LocalDate;
import java.util.List;

public record RouteOptimizeRequest(
        LocalDate planDate,
        Long driverId,
        Long vehicleId,
        Double maxPayloadKg,
        Double depotLat,
        Double depotLng,
        @NotEmpty(message = "La liste des arrêts ne peut pas être vide")
        @Valid
        List<RouteStopInput> stops
) {
}
