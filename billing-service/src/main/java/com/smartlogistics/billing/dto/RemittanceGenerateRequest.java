package com.smartlogistics.billing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record RemittanceGenerateRequest(@NotNull @Positive Long merchantId, @NotBlank String batchNumber,
        @NotBlank @Pattern(regexp = "\\d{24}") String bankRib24, @NotEmpty List<@Valid ShipmentFee> shipments) {
    public record ShipmentFee(@NotBlank String trackingNumber, @NotNull @PositiveOrZero BigDecimal deliveryFee,
            @NotNull @PositiveOrZero BigDecimal rtoFee) {}
}
