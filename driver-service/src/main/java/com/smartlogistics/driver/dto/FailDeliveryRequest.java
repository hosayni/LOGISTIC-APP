package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.FailureReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record FailDeliveryRequest(
        @NotNull(message = "Le motif d'échec est obligatoire")
        FailureReason failureReason,

        @Size(max = 500, message = "Les notes ne doivent pas dépasser 500 caractères")
        String failureNotes,

        LocalDate rescheduledDate
) {
}
