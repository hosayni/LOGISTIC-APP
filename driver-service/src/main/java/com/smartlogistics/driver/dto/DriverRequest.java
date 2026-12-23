package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.DriverStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DriverRequest(
        @NotBlank(message = "Le nom complet est obligatoire")
        @Size(max = 150, message = "Le nom complet ne doit pas dépasser 150 caractères")
        String fullName,

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "L'email n'est pas valide")
        @Size(max = 180, message = "L'email ne doit pas dépasser 180 caractères")
        String email,

        @NotBlank(message = "Le téléphone est obligatoire")
        @Size(max = 40, message = "Le téléphone ne doit pas dépasser 40 caractères")
        String phone,

        @NotBlank(message = "Le numéro de permis est obligatoire")
        @Size(max = 60, message = "Le numéro de permis ne doit pas dépasser 60 caractères")
        String licenseNumber,

        @NotBlank(message = "La catégorie de permis est obligatoire")
        @Size(max = 20, message = "La catégorie de permis ne doit pas dépasser 20 caractères")
        String licenseCategory,

        DriverStatus status
) {
}
