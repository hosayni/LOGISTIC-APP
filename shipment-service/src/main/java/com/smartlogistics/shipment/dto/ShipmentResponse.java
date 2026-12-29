package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.PaymentMode;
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
        Double totalWeightKg,
        Double totalVolumeM3,
        BigDecimal totalBillableWeightKg,
        PaymentMode paymentMode,
        BigDecimal codAmount,
        BigDecimal codFeeAmount,
        LocalDateTime createdAt,
        List<ParcelResponse> parcels
) {
}
