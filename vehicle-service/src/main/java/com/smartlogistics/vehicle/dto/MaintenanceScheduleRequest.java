package com.smartlogistics.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MaintenanceScheduleRequest(
        @NotNull(message = "L'identifiant du véhicule est obligatoire")
        Long vehicleId,

        @NotBlank(message = "Le type de tâche de maintenance est obligatoire")
        @Size(max = 120, message = "Le type de tâche ne doit pas dépasser 120 caractères")
        String taskType,

        @Positive(message = "L'intervalle kilométrique doit être strictement positif")
        Double distanceIntervalKm,

        @Positive(message = "L'intervalle en jours doit être strictement positif")
        Integer dateIntervalDays,

        Boolean active
) {
}
