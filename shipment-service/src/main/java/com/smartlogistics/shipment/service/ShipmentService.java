package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ShipmentService {

    ShipmentResponse createShipment(ShipmentRequest request);

    ShipmentResponse createShipment(ShipmentRequest request, String idempotencyKey);

    ShipmentQuoteResponse calculateQuote(ShipmentQuoteRequest request);

    ShipmentResponse getShipmentById(Long id);

    ShipmentResponse getShipmentByTrackingCode(String trackingCode);

    Page<ShipmentResponse> getShipments(ShipmentStatus status, Long clientId, String trackingCode, Pageable pageable);

    ShipmentResponse updateStatus(Long id, ShipmentStatus newStatus);

    ShipmentResponse updateStatus(Long id, StatusUpdateRequest request, String actorId);

    ShipmentResponse cancelShipment(Long id);

    List<StatusHistoryResponse> getStatusHistory(Long id);

    List<NotificationLogResponse> getNotifications(Long clientId);
}
