package com.smartlogistics.client.controller;

import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;
import com.smartlogistics.client.entity.Client;
import com.smartlogistics.client.entity.NotificationPreference;
import com.smartlogistics.client.repository.ClientRepository;
import com.smartlogistics.client.service.ClientService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ClientControllerTest {

    @Test
    void clientUpdateShouldPreserveEmailAndCompanyId() {
        ClientService service = mock(ClientService.class);
        ClientRepository repo = mock(ClientRepository.class);
        ClientController controller = new ClientController(service);
        ReflectionTestUtils.setField(controller, "profiles", repo);

        ClientResponse existing = new ClientResponse(
                5L, "Client A", "owner@company.ma", "+212600000001", "+212600000001", "MA",
                false, 42L, NotificationPreference.EMAIL, true, LocalDateTime.now(), List.of());
        when(service.getClientById(5L)).thenReturn(existing);
        when(repo.findByUserIdAndActiveTrue(2L)).thenReturn(Optional.of(Client.builder().id(5L).userId(2L).build()));
        when(service.updateClient(eq(5L), any())).thenReturn(existing);

        ClientRequest attemptedTamper = new ClientRequest(
                "Client A Modifié", "hijack@other.ma", "+212600000002", NotificationPreference.BOTH, "MA", 999L);
        controller.update(5L, attemptedTamper, "CLIENT", 2L, 5L, "owner@company.ma");

        ArgumentCaptor<ClientRequest> captor = ArgumentCaptor.forClass(ClientRequest.class);
        verify(service).updateClient(eq(5L), captor.capture());
        assertThat(captor.getValue().email()).isEqualTo("owner@company.ma");
        assertThat(captor.getValue().companyId()).isEqualTo(42L);
        assertThat(captor.getValue().fullName()).isEqualTo("Client A Modifié");
    }

    @Test
    void clientCannotUpdateAnotherClientsProfileBySpoofingEmail() {
        ClientService service = mock(ClientService.class);
        ClientRepository repo = mock(ClientRepository.class);
        ClientController controller = new ClientController(service);
        ReflectionTestUtils.setField(controller, "profiles", repo);

        ClientResponse victim = new ClientResponse(
                9L, "Victim", "victim@company.ma", "+212600000009", "+212600000009", "MA",
                false, 10L, NotificationPreference.EMAIL, true, LocalDateTime.now(), List.of());
        when(service.getClientById(9L)).thenReturn(victim);
        when(repo.findByUserIdAndActiveTrue(2L)).thenReturn(Optional.of(Client.builder().id(5L).userId(2L).build()));

        ClientRequest body = new ClientRequest(
                "Tamper", "victim@company.ma", "+212600000009", NotificationPreference.EMAIL, "MA", 10L);
        assertThatThrownBy(() -> controller.update(9L, body, "CLIENT", 2L, 5L, "victim@company.ma"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verify(service, never()).updateClient(any(), any());
    }
}
