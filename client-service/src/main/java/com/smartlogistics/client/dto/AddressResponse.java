package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.AddressType;

public record AddressResponse(
        Long id,
        String street,
        String city,
        String postalCode,
        String country,
        AddressType type,
        Long clientId
) {
}
