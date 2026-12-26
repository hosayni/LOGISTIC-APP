package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.VehicleDocumentType;

import java.time.Instant;
import java.time.LocalDate;

public record VehicleDocumentResponse(
        Long id,
        Long vehicleId,
        VehicleDocumentType docType,
        String referenceNumber,
        LocalDate issueDate,
        LocalDate expiryDate,
        String storageKey,
        boolean expired,
        Instant createdAt
) {
}
