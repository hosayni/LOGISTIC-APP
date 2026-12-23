package com.smartlogistics.billing.dto;
import jakarta.validation.constraints.*; import java.math.BigDecimal;
public record CalculateRequest(@NotNull @PositiveOrZero BigDecimal weightKg,@NotNull @PositiveOrZero BigDecimal volumeM3,@NotNull @PositiveOrZero BigDecimal distanceKm,@NotBlank String priority){}
