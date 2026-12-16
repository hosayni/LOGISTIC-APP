package com.smartlogistics.shipment.dto;

public record ParcelResponse(
        Long id,
        Double weightKg,
        Double volumeM3,
        boolean fragile
) {
}
