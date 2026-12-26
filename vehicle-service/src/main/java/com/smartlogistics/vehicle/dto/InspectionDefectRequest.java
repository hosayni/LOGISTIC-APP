package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.DefectSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InspectionDefectRequest(
        @NotBlank(message = "La catégorie du défaut est obligatoire")
        @Size(max = 80)
        String category,

        @NotNull(message = "La sévérité du défaut est obligatoire")
        DefectSeverity severity,

        @NotBlank(message = "La description du défaut est obligatoire")
        @Size(max = 500)
        String description,

        @Size(max = 500)
        String photoKey,

        Boolean resolved
) {
}
