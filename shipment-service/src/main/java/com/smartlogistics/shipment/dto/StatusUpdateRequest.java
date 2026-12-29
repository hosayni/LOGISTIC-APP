package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.ShipmentStatus;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record StatusUpdateRequest(
        @NotNull(message = "Le nouveau statut est obligatoire")
        ShipmentStatus status,
        String reasonCode,
        String actorId,
        LocalDateTime occurredAt,
        java.time.LocalDate retryOn
) {
    public StatusUpdateRequest(ShipmentStatus status, String reasonCode, String actorId, LocalDateTime occurredAt) {
        this(status, reasonCode, actorId, occurredAt, null);
    }

    public StatusUpdateRequest(ShipmentStatus status) {
        this(status, null, null, null);
    }
}
