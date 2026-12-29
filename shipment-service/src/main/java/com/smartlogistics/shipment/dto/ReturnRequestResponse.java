package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.ReturnStatus;

import java.time.LocalDateTime;

public record ReturnRequestResponse(
        Long id,
        Long originalShipmentId,
        Long returnShipmentId,
        String returnTrackingCode,
        String reason,
        ReturnStatus status,
        LocalDateTime createdAt
) {
}
