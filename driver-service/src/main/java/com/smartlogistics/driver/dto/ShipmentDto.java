package com.smartlogistics.driver.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ShipmentDto(
        Long id,
        String trackingCode,
        String status,
        Double totalWeightKg,
        Double totalVolumeM3,
        String paymentMode,
        java.math.BigDecimal codAmount,
        String paymentStatus,
        String shippingFeeStatus,
        String codStatus
) {
    public ShipmentDto(Long id, String trackingCode, String status, Double weight, Double volume) {
        this(id, trackingCode, status, weight, volume, "PREPAID", null, "PAID", "PAID", "NOT_APPLICABLE");
    }

    public ShipmentDto(Long id, String trackingCode, String status, Double weight, Double volume,
                       String paymentMode, java.math.BigDecimal codAmount) {
        this(id, trackingCode, status, weight, volume, paymentMode, codAmount, "UNPAID");
    }

    public ShipmentDto(Long id, String trackingCode, String status, Double weight, Double volume,
                       String paymentMode, java.math.BigDecimal codAmount, String paymentStatus) {
        this(id, trackingCode, status, weight, volume, paymentMode, codAmount, paymentStatus,
                "COD".equalsIgnoreCase(paymentMode) ? "UNPAID" : paymentStatus,
                "COD".equalsIgnoreCase(paymentMode) ? paymentStatus : "NOT_APPLICABLE");
    }

    public boolean isCodPaidOnline() {
        if (!"COD".equalsIgnoreCase(paymentMode)) {
            return false;
        }
        String effective = codStatus != null ? codStatus : paymentStatus;
        return "PAID".equalsIgnoreCase(effective);
    }
}
