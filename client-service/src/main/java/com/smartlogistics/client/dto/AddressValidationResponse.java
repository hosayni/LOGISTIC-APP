package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.AddressValidationStatus;

import java.util.List;

public record AddressValidationResponse(
        AddressValidationStatus validationStatus,
        String normalizedStreet,
        String normalizedCity,
        String normalizedPostalCode,
        String normalizedCountry,
        String countryIso,
        Double latitude,
        Double longitude,
        String deliveryInstructions,
        String pudoCode,
        List<String> warnings
) {
}
