package com.smartlogistics.client.mapper;

import com.smartlogistics.client.dto.AddressRequest;
import com.smartlogistics.client.dto.AddressResponse;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;
import com.smartlogistics.client.entity.Address;
import com.smartlogistics.client.entity.AddressValidationStatus;
import com.smartlogistics.client.entity.Client;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class ClientMapper {

    public Client toEntity(ClientRequest request) {
        return Client.builder()
                .fullName(request.fullName().trim())
                .email(request.email().trim().toLowerCase())
                .phone(request.phone().trim())
                .phoneVerified(false)
                .companyId(request.companyId())
                .notificationPreference(request.notificationPreference())
                .active(true)
                .build();
    }

    public void updateEntity(Client client, ClientRequest request) {
        client.setFullName(request.fullName().trim());
        client.setEmail(request.email().trim().toLowerCase());
        client.setPhone(request.phone().trim());
        client.setCompanyId(request.companyId());
        client.setNotificationPreference(request.notificationPreference());
    }

    public ClientResponse toResponse(Client client) {
        List<AddressResponse> addressResponses = client.getAddresses() == null
                ? Collections.emptyList()
                : client.getAddresses().stream()
                        .map(this::toAddressResponse)
                        .toList();

        return new ClientResponse(
                client.getId(),
                client.getFullName(),
                client.getEmail(),
                client.getPhone(),
                client.getPhoneE164(),
                client.getPhoneCountryIso(),
                client.isPhoneVerified(),
                client.getCompanyId(),
                client.getNotificationPreference(),
                client.isActive(),
                client.getCreatedAt(),
                addressResponses
        );
    }

    public Address toAddressEntity(AddressRequest request, Client client) {
        String normalizedPostalCode = request.postalCode() == null || request.postalCode().isBlank()
                ? null
                : request.postalCode().trim();
        String normalizedInstructions = request.deliveryInstructions() == null || request.deliveryInstructions().isBlank()
                ? null
                : request.deliveryInstructions().trim();
        String normalizedPudoCode = request.pudoCode() == null || request.pudoCode().isBlank()
                ? null
                : request.pudoCode().trim().toUpperCase();

        return Address.builder()
                .street(request.street().trim())
                .city(request.city().trim())
                .postalCode(normalizedPostalCode)
                .country(request.country().trim())
                .type(request.type())
                .validationStatus(AddressValidationStatus.PENDING)
                .latitude(request.latitude())
                .longitude(request.longitude())
                .deliveryInstructions(normalizedInstructions)
                .pudoCode(normalizedPudoCode)
                .client(client)
                .build();
    }

    public Address toAddressEntity(AddressRequest request, Client client, AddressValidationResponse validation) {
        return Address.builder()
                .street(validation.normalizedStreet())
                .city(validation.normalizedCity())
                .postalCode(validation.normalizedPostalCode())
                .country(validation.normalizedCountry())
                .type(request.type())
                .validationStatus(validation.validationStatus())
                .latitude(validation.latitude())
                .longitude(validation.longitude())
                .deliveryInstructions(validation.deliveryInstructions())
                .pudoCode(validation.pudoCode())
                .client(client)
                .build();
    }

    public AddressResponse toAddressResponse(Address address) {
        Long clientId = address.getClient() != null ? address.getClient().getId() : null;
        return new AddressResponse(
                address.getId(),
                address.getStreet(),
                address.getCity(),
                address.getPostalCode(),
                address.getCountry(),
                address.getType(),
                address.getValidationStatus(),
                address.getLatitude(),
                address.getLongitude(),
                address.getDeliveryInstructions(),
                address.getPudoCode(),
                clientId
        );
    }
}
