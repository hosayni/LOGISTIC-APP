package com.smartlogistics.driver.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AssignmentRequest(
        @NotNull(message = "L'identifiant du chauffeur est obligatoire")
        Long driverId,

        @NotNull(message = "L'identifiant du véhicule est obligatoire")
        Long vehicleId,

        @NotNull(message = "L'identifiant de l'expédition est obligatoire")
        Long shipmentId,

        @Size(max = 500, message = "Les notes ne doivent pas dépasser 500 caractères")
        String notes
) {
}
