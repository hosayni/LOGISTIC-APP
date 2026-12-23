package com.smartlogistics.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MaintenanceLogRequest(
        @NotNull(message = "La date d'entretien est obligatoire")
        LocalDate date,

        @NotBlank(message = "La description est obligatoire")
        @Size(max = 500, message = "La description ne doit pas dépasser 500 caractères")
        String description,

        @NotNull(message = "Le coût est obligatoire")
        @PositiveOrZero(message = "Le coût doit être positif ou nul")
        BigDecimal cost
) {
}
