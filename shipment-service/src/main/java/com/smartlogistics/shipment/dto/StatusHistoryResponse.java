package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.ShipmentStatus;

import java.time.LocalDateTime;

public record StatusHistoryResponse(
        Long id,
        Long shipmentId,
        ShipmentStatus previousStatus,
        ShipmentStatus newStatus,
        String reasonCode,
        String actorId,
        LocalDateTime occurredAt,
        LocalDateTime recordedAt
) {
}
