package com.smartlogistics.shipment.mapper;

import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.*;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ShipmentMapper {

    public ShipmentResponse toResponse(Shipment shipment) {
        List<ParcelResponse> parcelResponses = shipment.getParcels().stream()
                .map(this::toParcelResponse)
                .toList();
        double totalWeightKg = shipment.getParcels().stream()
                .mapToDouble(p -> p.getWeightKg() != null ? p.getWeightKg() : 0.0)
                .sum();
        double totalVolumeM3 = shipment.getParcels().stream()
                .mapToDouble(p -> p.getVolumeM3() != null ? p.getVolumeM3() : 0.0)
                .sum();
        return new ShipmentResponse(
                shipment.getId(),
                shipment.getTrackingCode(),
                shipment.getClientId(),
                shipment.getOriginAddress(),
                shipment.getDestinationAddress(),
                shipment.getPriority(),
                shipment.getStatus(),
                shipment.getEstimatedDelivery(),
                Math.round(totalWeightKg * 100.0) / 100.0,
                Math.round(totalVolumeM3 * 10000.0) / 10000.0,
                shipment.getTotalBillableWeightKg(),
                shipment.getPaymentMode() != null ? shipment.getPaymentMode() : PaymentMode.PREPAID,
                shipment.getCodAmount(),
                shipment.getCodFeeAmount(),
                shipment.getCreatedAt(),
                parcelResponses,
                shipment.getShippingPrice(),
                shipment.getPaymentMode() == PaymentMode.COD
                        ? shipment.effectiveCodStatus()
                        : shipment.effectiveShippingFeeStatus(),
                shipment.effectiveShippingFeeStatus(),
                shipment.effectiveCodStatus(),
                shipment.isFeeExempt(),
                shipment.isDelayed()
        );
    }

    public ParcelResponse toParcelResponse(Parcel parcel) {
        return new ParcelResponse(
                parcel.getId(),
                parcel.getWeightKg(),
                parcel.getVolumeM3(),
                parcel.isFragile(),
                parcel.getLengthCm(),
                parcel.getWidthCm(),
                parcel.getHeightCm(),
                parcel.getVolumetricDivisor() != null ? parcel.getVolumetricDivisor() : 5000,
                parcel.getVolumetricWeightKg(),
                parcel.getBillableWeightKg(),
                parcel.getAnomaly()
        );
    }

    public NotificationLogResponse toNotificationResponse(NotificationLog log) {
        return new NotificationLogResponse(
                log.getId(),
                log.getShipmentId(),
                log.getTrackingCode(),
                log.getClientId(),
                log.getRoutingKey(),
                log.getStatus(),
                log.getMessage(),
                log.getCreatedAt()
        );
    }

    public StatusHistoryResponse toStatusHistoryResponse(ShipmentStatusHistory history) {
        return new StatusHistoryResponse(
                history.getId(),
                history.getShipmentId(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getReasonCode(),
                history.getActorId(),
                history.getOccurredAt(),
                history.getRecordedAt()
        );
    }
}
