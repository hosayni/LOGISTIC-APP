package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AddressRequest;
import com.smartlogistics.client.dto.AddressResponse;
import com.smartlogistics.client.dto.AddressValidationRequest;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;

import java.util.List;

public interface ClientService {

    ClientResponse createClient(ClientRequest request);

    List<ClientResponse> getAllActiveClients();

    ClientResponse getClientById(Long id);

    ClientResponse updateClient(Long id, ClientRequest request);

    void softDeleteClient(Long id);

    AddressResponse addAddress(Long clientId, AddressRequest request);

    List<AddressResponse> getClientAddresses(Long clientId);

    AddressValidationResponse validateAddress(AddressValidationRequest request);
}
