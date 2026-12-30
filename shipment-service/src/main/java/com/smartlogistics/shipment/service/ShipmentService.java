package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;

public interface ShipmentService {

    ShipmentResponse createShipment(ShipmentRequest request);

    ShipmentResponse createShipment(ShipmentRequest request, String idempotencyKey);

    ShipmentQuoteResponse calculateQuote(ShipmentQuoteRequest request);

    ShipmentResponse getShipmentById(Long id);

    ShipmentResponse getShipmentByTrackingCode(String trackingCode);

    Page<ShipmentResponse> getShipments(ShipmentStatus status, Long clientId, String trackingCode, Pageable pageable);

    default Page<ShipmentResponse> getShipments(ShipmentStatus status, Long clientId, Long driverUserId, String trackingCode, Pageable pageable) {
        return getShipments(status, clientId, trackingCode, pageable);
    }

    ShipmentResponse updateStatus(Long id, ShipmentStatus newStatus);

    ShipmentResponse updateStatus(Long id, StatusUpdateRequest request, String actorId);

    ShipmentResponse updateCodAmount(Long id, BigDecimal codAmount);

    default ShipmentResponse repriceShipment(Long id) {
        throw new UnsupportedOperationException("Recalcul tarifaire non implémenté");
    }

    default ShipmentResponse markLost(Long id) {
        throw new UnsupportedOperationException("Déclaration de perte non implémentée");
    }

    ShipmentResponse cancelShipment(Long id);

    default ShipmentResponse cancelShipment(Long id, boolean clientRequested) {
        return cancelShipment(id);
    }

    default boolean isAssignedToDriver(Long shipmentId, Long driverUserId) {
        return false;
    }

    ReturnRequestResponse createReturnRequest(Long originalShipmentId, String reason);

    ReturnRequestResponse createReturnRequest(Long originalShipmentId, String reason, List<Long> parcelIds);

    ReturnRequestResponse approveReturnRequest(Long returnId);

    default ReturnRequestResponse rejectReturnRequest(Long returnId, String reason) {
        throw new UnsupportedOperationException("Rejet RMA non implémenté");
    }

    ReturnRequestResponse completeReturnRequest(Long returnId);

    List<ReturnRequestResponse> getReturnRequests(Long originalShipmentId);

    BulkImportReport bulkImportCsv(MultipartFile file);

    List<StatusHistoryResponse> getStatusHistory(Long id);

    List<NotificationLogResponse> getNotifications(Long clientId);
}
