package com.smartlogistics.shipment.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ClientDto(Long id, String fullName, String email, String phone, boolean active,
                        List<Address> addresses) {
    public ClientDto(Long id, String fullName, String email, String phone, boolean active) {
        this(id, fullName, email, phone, active, List.of());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(String street, String city, String postalCode, String country, String type,
                          String validationStatus, Double latitude, Double longitude) {
        String formatted() {
            return Stream.of(street, city, postalCode, country).filter(s -> s != null && !s.isBlank())
                    .map(String::trim).collect(Collectors.joining(", "));
        }
    }

    public Optional<Address> positionFor(String destination) {
        if (addresses == null) return Optional.empty();
        var matches = addresses.stream().filter(a -> "SHIPPING".equals(a.type())
                && !"INVALID".equals(a.validationStatus()) && a.formatted().equals(destination))
                .limit(2).toList();
        if (matches.size() != 1) return Optional.empty();
        return Optional.of(matches.get(0)).filter(a -> a.latitude() != null && Math.abs(a.latitude()) <= 90
                && a.longitude() != null && Math.abs(a.longitude()) <= 180);
    }
}
