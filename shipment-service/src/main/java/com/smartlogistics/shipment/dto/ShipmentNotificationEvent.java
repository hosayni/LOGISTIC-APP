package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.ShipmentStatus;

import java.time.LocalDateTime;

public record ShipmentNotificationEvent(
        Long shipmentId,
        String trackingCode,
        Long clientId,
        ShipmentStatus previousStatus,
        ShipmentStatus newStatus,
        Priority priority,
        String routingKey,
        String message,
        LocalDateTime timestamp
) {
}
