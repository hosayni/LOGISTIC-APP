package com.smartlogistics.shipment.dto;

import java.math.BigDecimal;

public record ParcelResponse(
        Long id,
        Double weightKg,
        Double volumeM3,
        boolean fragile,
        BigDecimal lengthCm,
        BigDecimal widthCm,
        BigDecimal heightCm,
        Integer volumetricDivisor,
        BigDecimal volumetricWeightKg,
        BigDecimal billableWeightKg,
        String anomaly
) {
}
