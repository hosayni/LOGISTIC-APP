package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AddressRequest;
import com.smartlogistics.client.dto.AddressResponse;
import com.smartlogistics.client.dto.AddressValidationRequest;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;
import com.smartlogistics.client.entity.Address;
import com.smartlogistics.client.entity.AddressType;
import com.smartlogistics.client.entity.AddressValidationStatus;
import com.smartlogistics.client.entity.Client;
import com.smartlogistics.client.entity.NotificationPreference;
import com.smartlogistics.client.exception.BusinessRuleException;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.exception.ResourceNotFoundException;
import com.smartlogistics.client.mapper.ClientMapper;
import com.smartlogistics.client.repository.AddressRepository;
import com.smartlogistics.client.repository.ClientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientServiceImplTest {

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private AddressRepository addressRepository;

    private ClientServiceImpl clientService;

    @BeforeEach
    void setUp() {
        clientService = new ClientServiceImpl(clientRepository, addressRepository, new ClientMapper());
    }

    @Test
    void createClientShouldNormalizeEmailAndPersist() {
        ClientRequest request = new ClientRequest(
                "Yasmine Alami",
                "Yasmine.Alami@Atlas.ma",
                "+212600112233",
                NotificationPreference.BOTH
        );
        when(clientRepository.existsByEmailIgnoreCase("yasmine.alami@atlas.ma")).thenReturn(false);
        when(clientRepository.save(any(Client.class))).thenAnswer(inv -> {
            Client entity = inv.getArgument(0);
            entity.setId(1L);
            entity.setCreatedAt(LocalDateTime.now());
            return entity;
        });

        ClientResponse response = clientService.createClient(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.email()).isEqualTo("yasmine.alami@atlas.ma");
        assertThat(response.active()).isTrue();
        verify(clientRepository).save(any(Client.class));
    }

    @Test
    void createClientShouldThrowWhenEmailAlreadyExists() {
        ClientRequest request = new ClientRequest(
                "Yasmine Alami",
                "yasmine@atlas.ma",
                "+212600112233",
                NotificationPreference.EMAIL
        );
        when(clientRepository.existsByEmailIgnoreCase("yasmine@atlas.ma")).thenReturn(true);

        assertThatThrownBy(() -> clientService.createClient(request))
                .isInstanceOf(DuplicateResourceException.class);
        verify(clientRepository, never()).save(any());
    }

    @Test
    void getAllActiveClientsShouldReturnMappedList() {
        Client c1 = sampleClient(1L, "Client One", "c1@test.ma");
        Client c2 = sampleClient(2L, "Client Two", "c2@test.ma");
        when(clientRepository.findByActiveTrue()).thenReturn(List.of(c1, c2));

        List<ClientResponse> result = clientService.getAllActiveClients();

        assertThat(result).hasSize(2);
        assertThat(result).extracting(ClientResponse::email).containsExactly("c1@test.ma", "c2@test.ma");
    }

    @Test
    void getClientByIdShouldThrowWhenMissingOrInactive() {
        when(clientRepository.findByIdAndActiveTrue(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> clientService.getClientById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateClientShouldUpdateFieldsWhenEmailIsAvailable() {
        Client existing = sampleClient(1L, "Ancien Nom", "old@test.ma");
        ClientRequest updateRequest = new ClientRequest(
                "Nouveau Nom",
                "new@test.ma",
                "+212699887766",
                NotificationPreference.SMS
        );
        when(clientRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(existing));
        when(clientRepository.existsByEmailIgnoreCaseAndIdNot("new@test.ma", 1L)).thenReturn(false);
        when(clientRepository.save(existing)).thenReturn(existing);

        ClientResponse result = clientService.updateClient(1L, updateRequest);

        assertThat(result.fullName()).isEqualTo("Nouveau Nom");
        assertThat(result.email()).isEqualTo("new@test.ma");
        assertThat(result.notificationPreference()).isEqualTo(NotificationPreference.SMS);
    }

    @Test
    void updateClientShouldThrowWhenEmailBelongsToAnotherClient() {
        Client existing = sampleClient(1L, "Client One", "one@test.ma");
        ClientRequest updateRequest = new ClientRequest(
                "Client One",
                "taken@test.ma",
                "+212611111111",
                NotificationPreference.EMAIL
        );
        when(clientRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(existing));
        when(clientRepository.existsByEmailIgnoreCaseAndIdNot("taken@test.ma", 1L)).thenReturn(true);

        assertThatThrownBy(() -> clientService.updateClient(1L, updateRequest))
                .isInstanceOf(DuplicateResourceException.class);
        verify(clientRepository, never()).save(any());
    }

    @Test
    void softDeleteClientShouldSetActiveFalse() {
        Client existing = sampleClient(5L, "Client Delete", "del@test.ma");
        when(clientRepository.findByIdAndActiveTrue(5L)).thenReturn(Optional.of(existing));

        clientService.softDeleteClient(5L);

        assertThat(existing.isActive()).isFalse();
        verify(clientRepository).save(existing);
    }

    @Test
    void addAddressShouldSaveAddressLinkedToClient() {
        Client existing = sampleClient(1L, "Client Addr", "addr@test.ma");
        AddressRequest request = new AddressRequest(
                "12 Bd Zerktouni",
                "Casablanca",
                "20000",
                "Maroc",
                AddressType.SHIPPING
        );
        when(clientRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(existing));
        when(addressRepository.save(any(Address.class))).thenAnswer(inv -> {
            Address addr = inv.getArgument(0);
            addr.setId(10L);
            return addr;
        });

        AddressResponse response = clientService.addAddress(1L, request);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.clientId()).isEqualTo(1L);
        assertThat(response.city()).isEqualTo("Casablanca");
        assertThat(response.type()).isEqualTo(AddressType.SHIPPING);
    }

    @Test
    void getClientAddressesShouldReturnClientAddressBook() {
        Client existing = sampleClient(1L, "Client Addr", "addr@test.ma");
        Address address = Address.builder()
                .id(3L)
                .street("45 Avenue Hassan II")
                .city("Rabat")
                .postalCode("10000")
                .country("Maroc")
                .type(AddressType.BILLING)
                .client(existing)
                .build();
        when(clientRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(existing));
        when(addressRepository.findByClientId(1L)).thenReturn(List.of(address));

        List<AddressResponse> list = clientService.getClientAddresses(1L);

        assertThat(list).hasSize(1);
        assertThat(list.get(0).type()).isEqualTo(AddressType.BILLING);
        assertThat(list.get(0).city()).isEqualTo("Rabat");
    }

    @Test
    void createClientShouldNormalizeMoroccanPhoneToE164() {
        ClientRequest request = new ClientRequest(
                "Karim Benali",
                "karim@atlas.ma",
                "06 12 34 56 78",
                NotificationPreference.SMS
        );
        when(clientRepository.existsByEmailIgnoreCase("karim@atlas.ma")).thenReturn(false);
        when(clientRepository.save(any(Client.class))).thenAnswer(inv -> {
            Client entity = inv.getArgument(0);
            entity.setId(2L);
            entity.setCreatedAt(LocalDateTime.now());
            return entity;
        });

        ClientResponse response = clientService.createClient(request);

        assertThat(response.phoneE164()).isEqualTo("+212612345678");
        assertThat(response.phone()).isEqualTo("+212612345678");
        assertThat(response.phoneCountryIso()).isEqualTo("MA");
        assertThat(response.phoneVerified()).isFalse();
    }

    @Test
    void createClientShouldRejectInvalidPhoneNumber() {
        ClientRequest request = new ClientRequest(
                "Karim Benali",
                "karim@atlas.ma",
                "12345",
                NotificationPreference.SMS
        );
        when(clientRepository.existsByEmailIgnoreCase("karim@atlas.ma")).thenReturn(false);

        assertThatThrownBy(() -> clientService.createClient(request))
                .isInstanceOf(BusinessRuleException.class);
        verify(clientRepository, never()).save(any());
    }

    @Test
    void addAddressShouldAcceptRuralAddressWithoutPostalCodeAndStoreMetadata() {
        Client existing = sampleClient(1L, "Client Rural", "rural@test.ma");
        AddressRequest request = new AddressRequest(
                "Douar Tiznit Centre",
                "Tiznit",
                null,
                "Maroc",
                AddressType.SHIPPING,
                29.6974,
                -9.7316,
                "Appeler avant arrivée",
                "pudo-tz-02"
        );
        when(clientRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(existing));
        when(addressRepository.save(any(Address.class))).thenAnswer(inv -> {
            Address addr = inv.getArgument(0);
            addr.setId(12L);
            return addr;
        });

        AddressResponse response = clientService.addAddress(1L, request);

        assertThat(response.id()).isEqualTo(12L);
        assertThat(response.postalCode()).isNull();
        assertThat(response.validationStatus()).isEqualTo(AddressValidationStatus.WARNING);
        assertThat(response.latitude()).isEqualTo(29.6974);
        assertThat(response.longitude()).isEqualTo(-9.7316);
        assertThat(response.deliveryInstructions()).isEqualTo("Appeler avant arrivée");
        assertThat(response.pudoCode()).isEqualTo("PUDO-TZ-02");
    }

    @Test
    void validateAddressShouldReturnConsultativeResult() {
        AddressValidationRequest request = new AddressValidationRequest(
                "15 Avenue Mohammed V",
                "Rabat",
                "10000",
                "Maroc",
                34.0209,
                -6.8416,
                null,
                null
        );

        AddressValidationResponse response = clientService.validateAddress(request);

        assertThat(response.validationStatus()).isEqualTo(AddressValidationStatus.VERIFIED);
        assertThat(response.countryIso()).isEqualTo("MA");
        assertThat(response.warnings()).isEmpty();
    }

    private Client sampleClient(Long id, String fullName, String email) {
        return Client.builder()
                .id(id)
                .fullName(fullName)
                .email(email)
                .phone("+212600000000")
                .notificationPreference(NotificationPreference.BOTH)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();
    }
}
