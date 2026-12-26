package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.VehicleStatus;

import java.util.List;

public record ComplianceStatusResponse(
        Long vehicleId,
        boolean compliant,
        VehicleStatus vehicleStatus,
        List<VehicleDocumentResponse> expiredDocuments,
        List<VehicleDocumentResponse> expiringSoonDocuments
) {
}
