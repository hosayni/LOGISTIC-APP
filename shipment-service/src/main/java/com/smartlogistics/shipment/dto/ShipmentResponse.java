package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.PaymentStatus;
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
        List<ParcelResponse> parcels,
        BigDecimal shippingPrice,
        PaymentStatus paymentStatus,
        PaymentStatus shippingFeeStatus,
        PaymentStatus codStatus,
        boolean feeExempt,
        boolean delayed
) {
    public ShipmentResponse(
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
            List<ParcelResponse> parcels,
            BigDecimal shippingPrice,
            PaymentStatus paymentStatus,
            PaymentStatus shippingFeeStatus,
            PaymentStatus codStatus,
            boolean feeExempt
    ) {
        this(id, trackingCode, clientId, originAddress, destinationAddress, priority, status,
                estimatedDelivery, totalWeightKg, totalVolumeM3, totalBillableWeightKg,
                paymentMode, codAmount, codFeeAmount, createdAt, parcels, shippingPrice,
                paymentStatus, shippingFeeStatus, codStatus, feeExempt, false);
    }

    public ShipmentResponse(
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
            List<ParcelResponse> parcels,
            BigDecimal shippingPrice,
            PaymentStatus paymentStatus,
            PaymentStatus shippingFeeStatus,
            PaymentStatus codStatus
    ) {
        this(id, trackingCode, clientId, originAddress, destinationAddress, priority, status,
                estimatedDelivery, totalWeightKg, totalVolumeM3, totalBillableWeightKg,
                paymentMode, codAmount, codFeeAmount, createdAt, parcels, shippingPrice,
                paymentStatus, shippingFeeStatus, codStatus, false);
    }

    public ShipmentResponse(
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
            List<ParcelResponse> parcels,
            BigDecimal shippingPrice,
            PaymentStatus paymentStatus
    ) {
        this(id, trackingCode, clientId, originAddress, destinationAddress, priority, status,
                estimatedDelivery, totalWeightKg, totalVolumeM3, totalBillableWeightKg,
                paymentMode, codAmount, codFeeAmount, createdAt, parcels, shippingPrice, paymentStatus,
                paymentMode == PaymentMode.COD ? PaymentStatus.UNPAID : (paymentStatus != null ? paymentStatus : PaymentStatus.UNPAID),
                paymentMode == PaymentMode.COD ? (paymentStatus != null ? paymentStatus : PaymentStatus.UNPAID) : PaymentStatus.NOT_APPLICABLE);
    }

    public ShipmentResponse(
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
            List<ParcelResponse> parcels,
            BigDecimal shippingPrice
    ) {
        this(id, trackingCode, clientId, originAddress, destinationAddress, priority, status,
                estimatedDelivery, totalWeightKg, totalVolumeM3, totalBillableWeightKg,
                paymentMode, codAmount, codFeeAmount, createdAt, parcels, shippingPrice, PaymentStatus.UNPAID);
    }

    public ShipmentResponse(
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
        this(id, trackingCode, clientId, originAddress, destinationAddress, priority, status,
                estimatedDelivery, totalWeightKg, totalVolumeM3, totalBillableWeightKg,
                paymentMode, codAmount, codFeeAmount, createdAt, parcels, null, PaymentStatus.UNPAID);
    }
}
