package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.ShipmentStatus;

import java.time.LocalDateTime;

public record NotificationLogResponse(
        Long id,
        Long shipmentId,
        String trackingCode,
        Long clientId,
        String routingKey,
        ShipmentStatus status,
        String message,
        LocalDateTime createdAt
) {
}
