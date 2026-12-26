package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.NotificationPreference;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClientRequest(
        @NotBlank(message = "Le nom complet est obligatoire")
        @Size(min = 2, max = 120, message = "Le nom complet doit contenir entre 2 et 120 caractères")
        String fullName,

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "Format d'email invalide")
        @Size(max = 150, message = "L'email ne peut pas dépasser 150 caractères")
        String email,

        @NotBlank(message = "Le téléphone est obligatoire")
        @Size(min = 6, max = 30, message = "Le téléphone doit contenir entre 6 et 30 caractères")
        String phone,

        @NotNull(message = "La préférence de notification est obligatoire")
        NotificationPreference notificationPreference,

        @Size(max = 80, message = "Le pays par défaut ne peut pas dépasser 80 caractères")
        String defaultCountry,

        Long companyId
) {
    public ClientRequest(
            String fullName,
            String email,
            String phone,
            NotificationPreference notificationPreference
    ) {
        this(fullName, email, phone, notificationPreference, null, null);
    }

    public ClientRequest(
            String fullName,
            String email,
            String phone,
            NotificationPreference notificationPreference,
            String defaultCountry
    ) {
        this(fullName, email, phone, notificationPreference, defaultCountry, null);
    }
}
