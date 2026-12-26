package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.entity.CreditCheckMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CompanyAccountRequest(
        @NotBlank(message = "La raison sociale est obligatoire")
        @Size(min = 2, max = 180, message = "La raison sociale doit contenir entre 2 et 180 caractères")
        String legalName,

        @NotBlank(message = "L'ICE est obligatoire")
        @Pattern(regexp = "^\\d{15}$", message = "L'ICE doit contenir exactement 15 chiffres")
        String taxIdIce,

        @Size(max = 30, message = "Le numéro de TVA ne peut pas dépasser 30 caractères")
        String vatNumber,

        @NotNull(message = "Le plafond de crédit est obligatoire")
        @DecimalMin(value = "0.00", message = "Le plafond de crédit ne peut pas être négatif")
        BigDecimal creditLimit,

        @DecimalMin(value = "0.00", message = "L'encours actuel ne peut pas être négatif")
        BigDecimal currentExposure,

        CreditCheckMode creditCheckMode,

        CompanyAccountStatus status
) {
}
