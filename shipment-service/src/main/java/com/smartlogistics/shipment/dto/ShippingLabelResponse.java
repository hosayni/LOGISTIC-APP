package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.LabelFormat;

import java.time.LocalDateTime;

public record ShippingLabelResponse(
        Long id,
        Long shipmentId,
        String trackingCode,
        LabelFormat format,
        String storageKey,
        int reprintCount,
        LocalDateTime generatedAt,
        String pdfReference
) {
}
