package com.smartlogistics.shipment.dto;

import java.math.BigDecimal;
import java.util.List;

public record ShipmentQuoteResponse(
        BigDecimal totalActualWeightKg,
        BigDecimal totalVolumetricWeightKg,
        BigDecimal totalBillableWeightKg,
        List<ParcelQuoteItem> parcels
) {
    public record ParcelQuoteItem(
            BigDecimal actualWeightKg,
            BigDecimal volumetricWeightKg,
            BigDecimal billableWeightKg,
            Double volumeM3,
            Integer volumetricDivisor
    ) {
    }
}
