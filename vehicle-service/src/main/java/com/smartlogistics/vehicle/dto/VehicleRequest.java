package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.VehicleStatus;
import com.smartlogistics.vehicle.entity.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record VehicleRequest(
        @NotBlank(message = "L'immatriculation est obligatoire")
        @Size(max = 40, message = "L'immatriculation ne doit pas dépasser 40 caractères")
        String licensePlate,

        @NotNull(message = "Le type de véhicule est obligatoire")
        VehicleType type,

        @NotNull(message = "La capacité en poids (kg) est obligatoire")
        @Positive(message = "La capacité en poids doit être strictement positive")
        Double maxWeightKg,

        @NotNull(message = "La capacité en volume (m3) est obligatoire")
        @Positive(message = "La capacité en volume doit être strictement positive")
        Double maxVolumeM3,

        VehicleStatus status
) {
}
