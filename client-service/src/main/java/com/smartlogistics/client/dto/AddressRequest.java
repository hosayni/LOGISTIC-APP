package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.AddressType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @NotBlank(message = "La rue est obligatoire")
        @Size(max = 200, message = "La rue ne peut pas dépasser 200 caractères")
        String street,

        @NotBlank(message = "La ville est obligatoire")
        @Size(max = 100, message = "La ville ne peut pas dépasser 100 caractères")
        String city,

        @NotBlank(message = "Le code postal est obligatoire")
        @Size(max = 20, message = "Le code postal ne peut pas dépasser 20 caractères")
        String postalCode,

        @NotBlank(message = "Le pays est obligatoire")
        @Size(max = 80, message = "Le pays ne peut pas dépasser 80 caractères")
        String country,

        @NotNull(message = "Le type d'adresse est obligatoire")
        AddressType type
) {
}
