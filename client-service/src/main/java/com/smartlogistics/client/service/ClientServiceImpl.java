package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AddressRequest;
import com.smartlogistics.client.dto.AddressResponse;
import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;
import com.smartlogistics.client.entity.Address;
import com.smartlogistics.client.entity.Client;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.exception.ResourceNotFoundException;
import com.smartlogistics.client.mapper.ClientMapper;
import com.smartlogistics.client.repository.AddressRepository;
import com.smartlogistics.client.repository.ClientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;
    private final AddressRepository addressRepository;
    private final ClientMapper clientMapper;

    @Override
    public ClientResponse createClient(ClientRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (clientRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("Un client existe déjà avec l'email : " + normalizedEmail);
        }
        Client entity = clientMapper.toEntity(request);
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
        clientMapper.updateEntity(existing, request);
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
        Address address = clientMapper.toAddressEntity(request, client);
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

    private Client findActiveClientOrThrow(Long id) {
        return clientRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable avec l'identifiant : " + id));
    }
}
