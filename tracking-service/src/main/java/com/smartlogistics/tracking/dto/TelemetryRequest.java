package com.smartlogistics.tracking.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record TelemetryRequest(
        @NotNull @Positive Long vehicleId,
        @NotNull @Positive Long shipmentId,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
        @NotNull @DecimalMin("0") @DecimalMax("250") Double speedKmh,
        @NotNull @PastOrPresent Instant recordedAt) {}
