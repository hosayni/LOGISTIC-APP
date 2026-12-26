package com.smartlogistics.driver.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReassignRequest(
        @NotNull(message = "L'identifiant du nouveau chauffeur est obligatoire")
        Long newDriverId,

        @NotNull(message = "L'identifiant du nouveau véhicule est obligatoire")
        Long newVehicleId,

        @Size(max = 300, message = "Le motif ne doit pas dépasser 300 caractères")
        String reason
) {
}
