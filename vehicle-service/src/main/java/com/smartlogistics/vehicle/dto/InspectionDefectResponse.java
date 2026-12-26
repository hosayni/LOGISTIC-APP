package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.DefectSeverity;

public record InspectionDefectResponse(
        Long id,
        String category,
        DefectSeverity severity,
        String description,
        String photoKey,
        boolean resolved
) {
}
