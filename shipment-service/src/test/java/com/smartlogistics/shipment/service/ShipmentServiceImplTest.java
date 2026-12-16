package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.client.ClientServiceClient;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.Shipment;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.exception.ClientValidationException;
import com.smartlogistics.shipment.exception.InvalidStatusTransitionException;
import com.smartlogistics.shipment.exception.ResourceNotFoundException;
import com.smartlogistics.shipment.exception.ShipmentCancellationException;
import com.smartlogistics.shipment.mapper.ShipmentMapper;
import com.smartlogistics.shipment.messaging.ShipmentEventProducer;
import com.smartlogistics.shipment.repository.NotificationLogRepository;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceImplTest {

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private NotificationLogRepository notificationLogRepository;

    @Mock
    private ClientServiceClient clientServiceClient;

    @Mock
    private ShipmentEventProducer eventProducer;

    @Spy
    private ShipmentMapper shipmentMapper = new ShipmentMapper();

    @InjectMocks
    private ShipmentServiceImpl shipmentService;

    private ShipmentRequest validRequest;

    @BeforeEach
    void setUp() {
        validRequest = new ShipmentRequest(
                1L,
                "Casablanca, Maarif",
                "Rabat, Agdal",
                Priority.EXPRESS,
                LocalDate.now().plusDays(2),
                List.of(new ParcelRequest(4.5, 0.25, true))
        );
    }

    @Test
    void createShipment_shouldSucceedAndPublishCreatedEvent() {
        when(clientServiceClient.getClientById(1L))
                .thenReturn(new ClientDto(1L, "Sara Alaoui", "sara@test.com", "0600000000", true));
        when(shipmentRepository.existsByTrackingCode(anyString())).thenReturn(false);
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(invocation -> {
            Shipment s = invocation.getArgument(0);
            s.setId(10L);
            s.setCreatedAt(LocalDateTime.now());
            return s;
        });

        ShipmentResponse response = shipmentService.createShipment(validRequest);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.trackingCode()).startsWith("SL-");
        assertThat(response.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(response.parcels()).hasSize(1);

        ArgumentCaptor<ShipmentNotificationEvent> eventCaptor = ArgumentCaptor.forClass(ShipmentNotificationEvent.class);
        verify(eventProducer).publishNotification(eventCaptor.capture());
        assertThat(eventCaptor.getValue().routingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_CREATED);
        assertThat(eventCaptor.getValue().newStatus()).isEqualTo(ShipmentStatus.CREATED);
    }

    @Test
    void createShipment_shouldThrowWhenClientNotFound() {
        Request dummyRequest = Request.create(
                Request.HttpMethod.GET, "/api/clients/1", Map.of(), null, StandardCharsets.UTF_8, new RequestTemplate());
        when(clientServiceClient.getClientById(1L))
                .thenThrow(new FeignException.NotFound("Not Found", dummyRequest, null, null));

        assertThatThrownBy(() -> shipmentService.createShipment(validRequest))
                .isInstanceOf(ClientValidationException.class);
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void createShipment_shouldThrowWhenClientInactive() {
        when(clientServiceClient.getClientById(1L))
                .thenReturn(new ClientDto(1L, "Inactive Client", "inactive@test.com", "0600000000", false));

        assertThatThrownBy(() -> shipmentService.createShipment(validRequest))
                .isInstanceOf(ClientValidationException.class);
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void getShipmentByTrackingCode_shouldThrowWhenNotFound() {
        when(shipmentRepository.findByTrackingCode("SL-UNKNOWN")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shipmentService.getShipmentByTrackingCode("SL-UNKNOWN"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateStatus_shouldPublishDeliveredRoutingKeyWhenDelivered() {
        Shipment shipment = Shipment.builder()
                .id(5L)
                .trackingCode("SL-12345678")
                .clientId(1L)
                .originAddress("Casa")
                .destinationAddress("Rabat")
                .priority(Priority.STANDARD)
                .status(ShipmentStatus.OUT_FOR_DELIVERY)
                .estimatedDelivery(LocalDate.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();

        when(shipmentRepository.findById(5L)).thenReturn(Optional.of(shipment));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse updated = shipmentService.updateStatus(5L, ShipmentStatus.DELIVERED);

        assertThat(updated.status()).isEqualTo(ShipmentStatus.DELIVERED);
        ArgumentCaptor<ShipmentNotificationEvent> eventCaptor = ArgumentCaptor.forClass(ShipmentNotificationEvent.class);
        verify(eventProducer).publishNotification(eventCaptor.capture());
        assertThat(eventCaptor.getValue().routingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_DELIVERED);
    }

    @Test
    void updateStatus_shouldPublishDelayedRoutingKeyWhenDelayed() {
        Shipment shipment = Shipment.builder()
                .id(6L)
                .trackingCode("SL-87654321")
                .clientId(1L)
                .originAddress("Casa")
                .destinationAddress("Tanger")
                .priority(Priority.EXPRESS)
                .status(ShipmentStatus.IN_TRANSIT)
                .estimatedDelivery(LocalDate.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();

        when(shipmentRepository.findById(6L)).thenReturn(Optional.of(shipment));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse updated = shipmentService.updateStatus(6L, ShipmentStatus.DELAYED);

        assertThat(updated.status()).isEqualTo(ShipmentStatus.DELAYED);
        ArgumentCaptor<ShipmentNotificationEvent> eventCaptor = ArgumentCaptor.forClass(ShipmentNotificationEvent.class);
        verify(eventProducer).publishNotification(eventCaptor.capture());
        assertThat(eventCaptor.getValue().routingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_DELAYED);
    }

    @Test
    void updateStatus_shouldRejectInvalidTransition() {
        Shipment shipment = Shipment.builder()
                .id(7L)
                .trackingCode("SL-INVALID1")
                .status(ShipmentStatus.CREATED)
                .build();

        when(shipmentRepository.findById(7L)).thenReturn(Optional.of(shipment));

        assertThatThrownBy(() -> shipmentService.updateStatus(7L, ShipmentStatus.DELIVERED))
                .isInstanceOf(InvalidStatusTransitionException.class);
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void cancelShipment_shouldSucceedWhenCreatedOrAssigned() {
        Shipment shipment = Shipment.builder()
                .id(8L)
                .trackingCode("SL-CANCEL1")
                .clientId(1L)
                .originAddress("Casa")
                .destinationAddress("Fes")
                .priority(Priority.STANDARD)
                .status(ShipmentStatus.ASSIGNED)
                .estimatedDelivery(LocalDate.now().plusDays(3))
                .createdAt(LocalDateTime.now())
                .build();

        when(shipmentRepository.findById(8L)).thenReturn(Optional.of(shipment));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse cancelled = shipmentService.cancelShipment(8L);

        assertThat(cancelled.status()).isEqualTo(ShipmentStatus.CANCELLED);
        verify(eventProducer).publishNotification(any(ShipmentNotificationEvent.class));
    }

    @Test
    void cancelShipment_shouldRejectWhenInTransit() {
        Shipment shipment = Shipment.builder()
                .id(9L)
                .trackingCode("SL-NOCANCEL")
                .status(ShipmentStatus.IN_TRANSIT)
                .build();

        when(shipmentRepository.findById(9L)).thenReturn(Optional.of(shipment));

        assertThatThrownBy(() -> shipmentService.cancelShipment(9L))
                .isInstanceOf(ShipmentCancellationException.class);
        verify(shipmentRepository, never()).save(any());
    }
}
