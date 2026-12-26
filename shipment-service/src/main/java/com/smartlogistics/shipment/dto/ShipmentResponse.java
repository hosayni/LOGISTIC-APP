package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.ShipmentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ShipmentResponse(
        Long id,
        String trackingCode,
        Long clientId,
        String originAddress,
        String destinationAddress,
        Priority priority,
        ShipmentStatus status,
        LocalDate estimatedDelivery,
        BigDecimal totalBillableWeightKg,
        LocalDateTime createdAt,
        List<ParcelResponse> parcels
) {
}
