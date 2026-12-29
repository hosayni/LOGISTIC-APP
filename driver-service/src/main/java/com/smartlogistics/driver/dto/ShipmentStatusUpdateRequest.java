package com.smartlogistics.driver.dto;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record ShipmentStatusUpdateRequest(
        String status, String reasonCode, java.time.LocalDate retryOn
) {
    public ShipmentStatusUpdateRequest(String status) {
        this(status, null, null);
    }
}
