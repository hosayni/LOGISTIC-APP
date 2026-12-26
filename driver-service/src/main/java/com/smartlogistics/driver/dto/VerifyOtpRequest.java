package com.smartlogistics.driver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyOtpRequest(
        @NotBlank(message = "Le code OTP est obligatoire")
        @Pattern(regexp = "\\d{6}", message = "Le code OTP doit contenir exactement 6 chiffres")
        String code,

        String recipientName
) {
}
