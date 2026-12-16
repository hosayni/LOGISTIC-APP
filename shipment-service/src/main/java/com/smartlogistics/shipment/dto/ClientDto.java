package com.smartlogistics.shipment.dto;

public record ClientDto(
        Long id,
        String fullName,
        String email,
        String phone,
        boolean active
) {
}
