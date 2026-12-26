package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.InspectionType;
import com.smartlogistics.vehicle.entity.SafetyStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record InspectionReportRequest(
        @NotNull(message = "Le type d'inspection (PRE_TRIP / POST_TRIP) est obligatoire")
        InspectionType inspectionType,

        @NotNull(message = "L'identifiant du chauffeur est obligatoire")
        Long driverId,

        SafetyStatus safetyStatus,

        @Valid
        List<InspectionDefectRequest> defects
) {
}
