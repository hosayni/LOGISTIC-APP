package com.smartlogistics.billing.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CodCollectRequest(@NotBlank String trackingNumber, @NotNull Long shipmentId,
        @NotNull @Positive Long driverId, @NotNull @Positive BigDecimal amount) {}
