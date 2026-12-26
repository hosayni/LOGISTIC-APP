package com.smartlogistics.vehicle.dto;

import com.smartlogistics.vehicle.entity.LicenseClass;
import com.smartlogistics.vehicle.entity.VehicleStatus;
import com.smartlogistics.vehicle.entity.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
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

        VehicleStatus status,

        @Size(max = 32, message = "Le VIN ne doit pas dépasser 32 caractères")
        String vin,

        @PositiveOrZero(message = "Le kilométrage doit être positif ou nul")
        Double currentOdometerKm,

        @Positive(message = "La charge utile maximale (kg) doit être strictement positive")
        Double maxPayloadKg,

        @Positive(message = "Le volume utile (m3) doit être strictement positif")
        Double cargoVolumeM3,

        @Positive(message = "La hauteur (m) doit être strictement positive")
        Double heightMeters,

        LicenseClass requiredLicenseClass,

        @Size(max = 255, message = "Les capacités ne doivent pas dépasser 255 caractères")
        String capabilities
) {
    public VehicleRequest(
            String licensePlate,
            VehicleType type,
            Double maxWeightKg,
            Double maxVolumeM3,
            VehicleStatus status
    ) {
        this(licensePlate, type, maxWeightKg, maxVolumeM3, status,
                null, null, null, null, null, null, null);
    }
}
