package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.AddressType;
import com.smartlogistics.client.entity.AddressValidationStatus;

public record AddressResponse(
        Long id,
        String street,
        String city,
        String postalCode,
        String country,
        AddressType type,
        AddressValidationStatus validationStatus,
        Double latitude,
        Double longitude,
        String deliveryInstructions,
        String pudoCode,
        Long clientId
) {
}
