package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.VehicleStatus;
import jakarta.validation.constraints.NotNull;

public record VehicleStatusUpdateRequest(
        @NotNull(message = "Le nouveau statut est obligatoire")
        VehicleStatus status
) {
}
