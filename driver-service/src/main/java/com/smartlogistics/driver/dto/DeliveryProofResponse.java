package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.ProofType;

import java.time.Instant;

public record DeliveryProofResponse(
        Long id,
        Long assignmentId,
        Long shipmentId,
        Long driverId,
        ProofType proofType,
        String recipientName,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        String storageKey,
        Double capturedLat,
        Double capturedLng,
        String downloadUrl,
        Instant capturedAt
) {
}
