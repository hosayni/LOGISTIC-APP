package com.smartlogistics.client.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreditCheckRequest(
        @NotNull(message = "Le montant demandé est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant demandé doit être strictement positif")
        BigDecimal amount,

        @Size(max = 64, message = "La référence d'expédition ne peut pas dépasser 64 caractères")
        String shipmentReference
) {
}
