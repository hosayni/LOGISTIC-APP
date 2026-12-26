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

        LocalDate rescheduledDate,

        @Size(max = 255, message = "La clé photo ne doit pas dépasser 255 caractères")
        String evidencePhotoKey
) {
    public FailDeliveryRequest(FailureReason failureReason, String failureNotes, LocalDate rescheduledDate) {
        this(failureReason, failureNotes, rescheduledDate, null);
    }
}
