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

        @Size(max = 20, message = "Le code postal ne peut pas dépasser 20 caractères")
        String postalCode,

        @NotBlank(message = "Le pays est obligatoire")
        @Size(max = 80, message = "Le pays ne peut pas dépasser 80 caractères")
        String country,

        @NotNull(message = "Le type d'adresse est obligatoire")
        AddressType type,

        Double latitude,

        Double longitude,

        @Size(max = 500, message = "Les instructions de livraison ne peuvent pas dépasser 500 caractères")
        String deliveryInstructions,

        @Size(max = 64, message = "Le code PUDO ne peut pas dépasser 64 caractères")
        String pudoCode
) {
    public AddressRequest(
            String street,
            String city,
            String postalCode,
            String country,
            AddressType type
    ) {
        this(street, city, postalCode, country, type, null, null, null, null);
    }
}
