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
        LocalDateTime timestamp,
        java.math.BigDecimal shippingPrice
) {
    public ShipmentNotificationEvent(Long id, String code, Long client, ShipmentStatus previous, ShipmentStatus status,
                                     Priority priority, String key, String message, LocalDateTime time) {
        this(id, code, client, previous, status, priority, key, message, time, null);
    }
}
