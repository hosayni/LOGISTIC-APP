package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.DriverStatus;
import jakarta.validation.constraints.NotNull;

public record DriverStatusUpdateRequest(
        @NotNull(message = "Le statut est obligatoire")
        DriverStatus status
) {
}
