package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AddressRequest;
import com.smartlogistics.client.dto.AddressResponse;
import com.smartlogistics.client.dto.AddressValidationRequest;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;
import com.smartlogistics.client.entity.Address;
import com.smartlogistics.client.entity.Client;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.exception.ResourceNotFoundException;
import com.smartlogistics.client.mapper.ClientMapper;
import com.smartlogistics.client.repository.AddressRepository;
import com.smartlogistics.client.repository.ClientRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@Transactional
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;
    private final AddressRepository addressRepository;
    private final ClientMapper clientMapper;
    private final PhoneNormalizationService phoneNormalizationService;
    private final AddressValidationService addressValidationService;

    public ClientServiceImpl(
            ClientRepository clientRepository,
            AddressRepository addressRepository,
            ClientMapper clientMapper
    ) {
        this(
                clientRepository,
                addressRepository,
                clientMapper,
                new PhoneNormalizationService(),
                new AddressValidationService()
        );
    }

    @Autowired
    public ClientServiceImpl(
            ClientRepository clientRepository,
            AddressRepository addressRepository,
            ClientMapper clientMapper,
            PhoneNormalizationService phoneNormalizationService,
            AddressValidationService addressValidationService
    ) {
        this.clientRepository = clientRepository;
        this.addressRepository = addressRepository;
        this.clientMapper = clientMapper;
        this.phoneNormalizationService = phoneNormalizationService;
        this.addressValidationService = addressValidationService;
    }

    @Override
    public ClientResponse createClient(ClientRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (clientRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("Un client existe déjà avec l'email : " + normalizedEmail);
        }
        PhoneNormalizationService.NormalizedPhone normalizedPhone =
                phoneNormalizationService.normalize(request.phone(), request.defaultCountry());

        Client entity = clientMapper.toEntity(request);
        entity.setPhone(normalizedPhone.phoneE164());
        entity.setPhoneE164(normalizedPhone.phoneE164());
        entity.setPhoneCountryIso(normalizedPhone.countryIso());
        entity.setPhoneVerified(false);

        Client saved = clientRepository.save(entity);
        return clientMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClientResponse> getAllActiveClients() {
        return clientRepository.findByActiveTrue().stream()
                .map(clientMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ClientResponse getClientById(Long id) {
        return clientMapper.toResponse(findActiveClientOrThrow(id));
    }

    @Override
    public ClientResponse updateClient(Long id, ClientRequest request) {
        Client existing = findActiveClientOrThrow(id);
        String normalizedEmail = request.email().trim().toLowerCase();
        if (clientRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new DuplicateResourceException("Un autre client utilise déjà l'email : " + normalizedEmail);
        }

        String defaultCountry = resolveDefaultCountry(request.defaultCountry(), existing);
        PhoneNormalizationService.NormalizedPhone normalizedPhone =
                phoneNormalizationService.normalize(request.phone(), defaultCountry);

        String previousE164 = existing.getPhoneE164();
        clientMapper.updateEntity(existing, request);
        existing.setPhone(normalizedPhone.phoneE164());
        existing.setPhoneE164(normalizedPhone.phoneE164());
        existing.setPhoneCountryIso(normalizedPhone.countryIso());
        if (!Objects.equals(previousE164, normalizedPhone.phoneE164())) {
            existing.setPhoneVerified(false);
        }

        Client updated = clientRepository.save(existing);
        return clientMapper.toResponse(updated);
    }

    @Override
    public void softDeleteClient(Long id) {
        Client existing = findActiveClientOrThrow(id);
        existing.setActive(false);
        clientRepository.save(existing);
    }

    @Override
    public AddressResponse addAddress(Long clientId, AddressRequest request) {
        Client client = findActiveClientOrThrow(clientId);
        AddressValidationResponse validation = addressValidationService.validate(new AddressValidationRequest(
                request.street(),
                request.city(),
                request.postalCode(),
                request.country(),
                request.latitude(),
                request.longitude(),
                request.deliveryInstructions(),
                request.pudoCode()
        ));
        Address address = clientMapper.toAddressEntity(request, client, validation);
        Address saved = addressRepository.save(address);
        return clientMapper.toAddressResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> getClientAddresses(Long clientId) {
        findActiveClientOrThrow(clientId);
        return addressRepository.findByClientId(clientId).stream()
                .map(clientMapper::toAddressResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AddressValidationResponse validateAddress(AddressValidationRequest request) {
        return addressValidationService.validate(request);
    }

    private String resolveDefaultCountry(String requestDefaultCountry, Client existing) {
        if (requestDefaultCountry != null && !requestDefaultCountry.isBlank()) {
            return requestDefaultCountry;
        }
        if (existing.getAddresses() != null && !existing.getAddresses().isEmpty()) {
            return existing.getAddresses().get(0).getCountry();
        }
        return PhoneNormalizationService.DEFAULT_COUNTRY_ISO;
    }

    private Client findActiveClientOrThrow(Long id) {
        return clientRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable avec l'identifiant : " + id));
    }
}
