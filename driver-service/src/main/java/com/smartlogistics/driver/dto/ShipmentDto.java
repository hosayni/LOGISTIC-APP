package com.smartlogistics.driver.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ShipmentDto(
        Long id,
        String trackingCode,
        String status,
        Double totalWeightKg,
        Double totalVolumeM3
) {
}
