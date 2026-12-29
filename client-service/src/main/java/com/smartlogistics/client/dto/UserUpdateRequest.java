package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @NotBlank(message = "Le nom complet est obligatoire")
        @Size(min = 2, max = 120, message = "Le nom complet doit contenir entre 2 et 120 caractères")
        String fullName,

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "Format d'email invalide")
        @Size(max = 150, message = "L'email ne peut pas dépasser 150 caractères")
        String email,

        @NotNull(message = "Le rôle est obligatoire")
        Role role,

        String password
) {
}
