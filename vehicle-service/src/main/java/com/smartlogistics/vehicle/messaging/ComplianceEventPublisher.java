package com.smartlogistics.vehicle.messaging;

import com.smartlogistics.vehicle.entity.VehicleDocumentType;

import java.time.LocalDate;

public interface ComplianceEventPublisher {

    void publishVehicleComplianceBlocked(Long vehicleId, Long documentId, VehicleDocumentType docType, LocalDate expiryDate);
}
