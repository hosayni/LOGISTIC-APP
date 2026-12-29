package com.smartlogistics.shipment.client;

import com.smartlogistics.shipment.exception.ClientValidationException;
import com.smartlogistics.shipment.exception.RemoteServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class ClientIntegrationServiceTest {

    @Mock
    private ClientServiceClient clientServiceClient;

    @InjectMocks
    private ClientIntegrationService clientIntegrationService;

    @Test
    void getClientByIdFallback_shouldThrowRemoteServiceUnavailableWhenClientServiceDown() {
        assertThatThrownBy(() -> clientIntegrationService.getClientByIdFallback(
                10L, new RuntimeException("Connection refused")))
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("client-service est temporairement indisponible");
    }

    @Test
    void getClientByIdFallback_shouldPropagateClientValidationException() {
        ClientValidationException ex = new ClientValidationException("Client introuvable");

        assertThatThrownBy(() -> clientIntegrationService.getClientByIdFallback(10L, ex))
                .isSameAs(ex);
    }
}
