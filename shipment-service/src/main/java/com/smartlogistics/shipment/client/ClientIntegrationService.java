package com.smartlogistics.shipment.client;

import com.smartlogistics.shipment.dto.ClientDto;
import com.smartlogistics.shipment.exception.ClientValidationException;
import com.smartlogistics.shipment.exception.RemoteServiceUnavailableException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientIntegrationService {

    private final ClientServiceClient clientServiceClient;

    @CircuitBreaker(name = "clientService", fallbackMethod = "getClientByIdFallback")
    public ClientDto getClientById(Long clientId) {
        try {
            return clientServiceClient.getClientById(clientId);
        } catch (FeignException.NotFound ex) {
            throw new ClientValidationException("Client introuvable avec l'identifiant : " + clientId);
        }
    }

    public ClientDto getClientByIdFallback(Long clientId, Throwable cause) {
        if (cause instanceof ClientValidationException validationEx) {
            throw validationEx;
        }
        log.error("Fallback Resilience4j [clientService#getClientById] pour clientId={} : {}",
                clientId, cause.getMessage());
        throw new RemoteServiceUnavailableException(
                "Impossible de valider le client #" + clientId + " : client-service est temporairement indisponible.",
                cause
        );
    }
}
