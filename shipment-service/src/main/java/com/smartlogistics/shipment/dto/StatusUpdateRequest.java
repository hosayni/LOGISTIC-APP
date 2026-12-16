package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.ShipmentStatus;
import jakarta.validation.constraints.NotNull;

public record StatusUpdateRequest(
        @NotNull(message = "Le nouveau statut est obligatoire")
        ShipmentStatus status
) {
}
