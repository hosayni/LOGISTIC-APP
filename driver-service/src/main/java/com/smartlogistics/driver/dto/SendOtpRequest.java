package com.smartlogistics.driver.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record SendOtpRequest(
        @NotBlank(message = "L'email du destinataire est obligatoire")
        @Email(message = "Email invalide")
        String recipientEmail
) {
}
