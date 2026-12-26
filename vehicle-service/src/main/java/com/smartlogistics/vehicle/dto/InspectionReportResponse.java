package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.InspectionType;
import com.smartlogistics.vehicle.entity.SafetyStatus;

import java.time.Instant;
import java.util.List;

public record InspectionReportResponse(
        Long id,
        Long vehicleId,
        Long driverId,
        InspectionType inspectionType,
        SafetyStatus safetyStatus,
        Instant submittedAt,
        List<InspectionDefectResponse> defects
) {
}
