package com.smartlogistics.shipment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartlogistics.shipment.client.ClientIntegrationService;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.*;
import com.smartlogistics.shipment.mapper.ShipmentMapper;
import com.smartlogistics.shipment.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Mock
    private ShipmentStatusHistoryRepository statusHistoryRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private ReturnRequestRepository returnRequestRepository;

    @Mock
    private ClientIntegrationService clientIntegrationService;

    @Spy
    private ShipmentMapper shipmentMapper = new ShipmentMapper();

    @Spy
    private VolumetricWeightService volumetricWeightService = new VolumetricWeightService();

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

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
    void createShipment_shouldSucceedAndEnqueueOutboxAndStatusHistory() {
        when(clientIntegrationService.getClientById(1L))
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
        assertThat(response.totalWeightKg()).isEqualTo(4.5);
        assertThat(response.totalVolumeM3()).isEqualTo(0.25);
        assertThat(response.totalBillableWeightKg()).isEqualByComparingTo("50.00");

        ArgumentCaptor<ShipmentStatusHistory> historyCaptor = ArgumentCaptor.forClass(ShipmentStatusHistory.class);
        verify(statusHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getNewStatus()).isEqualTo(ShipmentStatus.CREATED);

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getRoutingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_CREATED);
        assertThat(outboxCaptor.getValue().getStatus()).isEqualTo(OutboxStatus.PENDING);
    }

    @Test
    void createShipment_shouldReplayStoredResponseWhenIdempotencyKeyMatches() throws Exception {
        ShipmentResponse cached = new ShipmentResponse(
                42L, "SL-CACHED12", 1L, "Casa", "Rabat",
                Priority.EXPRESS, ShipmentStatus.CREATED, LocalDate.now().plusDays(2),
                4.5, 0.25, new BigDecimal("12.00"), PaymentMode.PREPAID, null, BigDecimal.ZERO,
                LocalDateTime.now(), List.of()
        );
        String requestJson = objectMapper.writeValueAsString(validRequest);
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest(requestJson.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : hashBytes) {
            hex.append(String.format("%02x", b));
        }

        IdempotencyRecord existing = IdempotencyRecord.builder()
                .id(1L)
                .idempotencyKey("idem-key-123")
                .requestHash(hex.toString())
                .httpStatus(201)
                .responseBody(objectMapper.writeValueAsString(cached))
                .status(IdempotencyStatus.COMPLETED)
                .createdAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build();

        when(idempotencyRecordRepository.findByIdempotencyKey("idem-key-123"))
                .thenReturn(Optional.of(existing));

        ShipmentResponse result = shipmentService.createShipment(validRequest, "idem-key-123");

        assertThat(result.id()).isEqualTo(42L);
        assertThat(result.trackingCode()).isEqualTo("SL-CACHED12");
        verify(shipmentRepository, never()).save(any());
        verify(clientIntegrationService, never()).getClientById(any());
    }

    @Test
    void createShipment_shouldThrowConflictWhenIdempotencyKeyReusedWithDifferentPayload() {
        IdempotencyRecord existing = IdempotencyRecord.builder()
                .id(1L)
                .idempotencyKey("idem-key-conflict")
                .requestHash("different-hash-value")
                .status(IdempotencyStatus.COMPLETED)
                .createdAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build();

        when(idempotencyRecordRepository.findByIdempotencyKey("idem-key-conflict"))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> shipmentService.createShipment(validRequest, "idem-key-conflict"))
                .isInstanceOf(IdempotencyConflictException.class);
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void createShipment_shouldThrowWhenClientNotFound() {
        when(clientIntegrationService.getClientById(1L))
                .thenThrow(new ClientValidationException("Client introuvable avec l'identifiant : 1"));

        assertThatThrownBy(() -> shipmentService.createShipment(validRequest))
                .isInstanceOf(ClientValidationException.class);
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void createShipment_shouldThrowWhenClientInactive() {
        when(clientIntegrationService.getClientById(1L))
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
        when(statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(5L)).thenReturn(Optional.empty());
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse updated = shipmentService.updateStatus(5L, ShipmentStatus.DELIVERED);

        assertThat(updated.status()).isEqualTo(ShipmentStatus.DELIVERED);
        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getRoutingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_DELIVERED);
        verify(statusHistoryRepository).save(any(ShipmentStatusHistory.class));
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
        when(statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(6L)).thenReturn(Optional.empty());
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse updated = shipmentService.updateStatus(6L, ShipmentStatus.DELAYED);

        assertThat(updated.status()).isEqualTo(ShipmentStatus.DELAYED);
        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getRoutingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_DELAYED);
    }

    @Test
    void updateStatus_shouldNotRegressStatusWhenOutOfOrderOccurredAt() {
        LocalDateTime latestTime = LocalDateTime.now();
        Shipment shipment = Shipment.builder()
                .id(11L)
                .trackingCode("SL-OUTORDER")
                .clientId(1L)
                .originAddress("Casa")
                .destinationAddress("Oujda")
                .priority(Priority.STANDARD)
                .status(ShipmentStatus.OUT_FOR_DELIVERY)
                .estimatedDelivery(LocalDate.now().plusDays(1))
                .createdAt(latestTime.minusDays(1))
                .build();

        ShipmentStatusHistory latest = ShipmentStatusHistory.builder()
                .shipmentId(11L)
                .newStatus(ShipmentStatus.OUT_FOR_DELIVERY)
                .occurredAt(latestTime)
                .build();

        when(shipmentRepository.findById(11L)).thenReturn(Optional.of(shipment));
        when(statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(11L))
                .thenReturn(Optional.of(latest));

        StatusUpdateRequest olderEvent = new StatusUpdateRequest(
                ShipmentStatus.AT_HUB, "LATE_SCAN", "driver@test.com", latestTime.minusHours(2));

        ShipmentResponse result = shipmentService.updateStatus(11L, olderEvent, null);

        assertThat(result.status()).isEqualTo(ShipmentStatus.OUT_FOR_DELIVERY);
        verify(shipmentRepository, never()).save(any());
        verify(statusHistoryRepository).save(any(ShipmentStatusHistory.class));
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    void updateStatus_shouldRejectInvalidTransition() {
        Shipment shipment = Shipment.builder()
                .id(7L)
                .trackingCode("SL-INVALID1")
                .status(ShipmentStatus.CREATED)
                .build();

        when(shipmentRepository.findById(7L)).thenReturn(Optional.of(shipment));
        when(statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(7L)).thenReturn(Optional.empty());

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
        verify(outboxEventRepository).save(any(OutboxEvent.class));
        verify(statusHistoryRepository).save(any(ShipmentStatusHistory.class));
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

    @Test
    void updateCodAmount_shouldRejectOncePickedUp() {
        Shipment pickedUp = Shipment.builder()
                .id(15L)
                .trackingCode("SL-CODLOCK")
                .status(ShipmentStatus.PICKED_UP)
                .paymentMode(PaymentMode.COD)
                .codAmount(new BigDecimal("250.00"))
                .build();

        when(shipmentRepository.findById(15L)).thenReturn(Optional.of(pickedUp));

        assertThatThrownBy(() -> shipmentService.updateCodAmount(15L, new BigDecimal("500.00")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("PICKED_UP");
    }

    @Test
    void createReturnRequest_shouldGenerateReverseShipmentAndRmaRecord() {
        Shipment original = Shipment.builder()
                .id(20L)
                .trackingCode("SL-ORIG2026")
                .clientId(1L)
                .originAddress("Casablanca")
                .destinationAddress("Marrakech")
                .priority(Priority.EXPRESS)
                .status(ShipmentStatus.DELIVERED)
                .totalBillableWeightKg(new BigDecimal("5.00"))
                .parcels(List.of(Parcel.builder().id(11L).weightKg(5.0).volumeM3(0.02).billableWeightKg(new BigDecimal("5.00")).build(),
                        Parcel.builder().id(12L).weightKg(2.0).volumeM3(0.01).build()))
                .build();

        when(shipmentRepository.lockShipment(20L)).thenReturn(Optional.of(original));
        when(shipmentRepository.existsByTrackingCode(anyString())).thenReturn(false);
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> {
            Shipment s = inv.getArgument(0);
            assertThat(s.getParcels()).hasSize(1);
            assertThat(s.getParcels().get(0).getReturnedFromParcelId()).isEqualTo(11L);
            s.setId(21L);
            return s;
        });
        when(returnRequestRepository.save(any(ReturnRequest.class))).thenAnswer(inv -> {
            ReturnRequest r = inv.getArgument(0);
            r.setId(301L);
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        ReturnRequestResponse rma = shipmentService.createReturnRequest(20L, "Produit endommagé", List.of(11L));

        assertThat(rma.id()).isEqualTo(301L);
        assertThat(rma.originalShipmentId()).isEqualTo(20L);
        assertThat(rma.returnShipmentId()).isEqualTo(21L);
        assertThat(rma.returnTrackingCode()).startsWith("SL-");
        assertThat(rma.status()).isEqualTo(ReturnStatus.REQUESTED);
    }

    @Test
    void returnRequiresDeliveredShipment() {
        when(shipmentRepository.lockShipment(42L)).thenReturn(Optional.of(Shipment.builder().status(ShipmentStatus.CREATED).build()));
        org.junit.jupiter.api.Assertions.assertThrows(com.smartlogistics.shipment.exception.BusinessRuleException.class,
                () -> shipmentService.createReturnRequest(42L, "Trop tôt"));
    }

    @Test
    void bulkImportCsv_shouldCreateValidRowsAndReportErrors() {
        String csv = "clientId,originAddress,destinationAddress,priority,weightKg,volumeM3\n"
                + "1,Casa,Rabat,EXPRESS,3.5,0.02\n"
                + "1,Casa,,STANDARD,-2,0.02\n";
        MockMultipartFile file = new MockMultipartFile(
                "file", "shipments.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        when(clientIntegrationService.getClientById(1L))
                .thenReturn(new ClientDto(1L, "Sara", "sara@test.com", "0600000000", true));
        when(shipmentRepository.existsByTrackingCode(anyString())).thenReturn(false);
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> {
            Shipment s = inv.getArgument(0);
            s.setId(77L);
            s.setCreatedAt(LocalDateTime.now());
            return s;
        });

        BulkImportReport report = shipmentService.bulkImportCsv(file);

        assertThat(report.totalRows()).isEqualTo(2);
        assertThat(report.createdCount()).isEqualTo(1);
        assertThat(report.createdTrackingCodes()).hasSize(1);
        assertThat(report.errors()).hasSize(1);
        assertThat(report.errors().get(0).lineNumber()).isEqualTo(3);
    }

    @Test
    void updateStatus_shouldSupportDriverServiceFailedAndReturnedStatuses() {
        Shipment outForDelivery = Shipment.builder()
                .id(30L)
                .trackingCode("SL-FAIL30")
                .clientId(1L)
                .originAddress("Casa")
                .destinationAddress("Rabat")
                .priority(Priority.STANDARD)
                .status(ShipmentStatus.OUT_FOR_DELIVERY)
                .estimatedDelivery(LocalDate.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();

        when(shipmentRepository.findById(30L)).thenReturn(Optional.of(outForDelivery));
        when(statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(30L)).thenReturn(Optional.empty());
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        ShipmentResponse failed = shipmentService.updateStatus(30L, ShipmentStatus.FAILED);
        assertThat(failed.status()).isEqualTo(ShipmentStatus.FAILED);

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> shipmentService.updateStatus(30L, ShipmentStatus.RETURNED));
        shipmentService.updateStatus(30L, ShipmentStatus.RETURN_IN_PROGRESS);
        ShipmentResponse returned = shipmentService.updateStatus(30L, ShipmentStatus.RETURNED);
        assertThat(returned.status()).isEqualTo(ShipmentStatus.RETURNED);
    }

    @Test
    void updateCodAmount_shouldRejectPaidPrepaidAndPaidCodShipments() {
        Shipment paidPrepaid = Shipment.builder()
                .id(40L).trackingCode("SL-PAID-PRE").clientId(1L)
                .originAddress("Casa").destinationAddress("Rabat")
                .priority(Priority.STANDARD).status(ShipmentStatus.CREATED)
                .paymentMode(PaymentMode.PREPAID)
                .shippingFeeStatus(PaymentStatus.PAID)
                .codStatus(PaymentStatus.NOT_APPLICABLE)
                .paymentStatus(PaymentStatus.PAID)
                .estimatedDelivery(LocalDate.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();
        Shipment paidCod = Shipment.builder()
                .id(41L).trackingCode("SL-PAID-COD").clientId(1L)
                .originAddress("Casa").destinationAddress("Rabat")
                .priority(Priority.STANDARD).status(ShipmentStatus.CREATED)
                .paymentMode(PaymentMode.COD)
                .shippingFeeStatus(PaymentStatus.UNPAID)
                .codStatus(PaymentStatus.PAID)
                .paymentStatus(PaymentStatus.PAID)
                .codAmount(new BigDecimal("200.00"))
                .estimatedDelivery(LocalDate.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();

        when(shipmentRepository.findById(40L)).thenReturn(Optional.of(paidPrepaid));
        when(shipmentRepository.findById(41L)).thenReturn(Optional.of(paidCod));

        assertThatThrownBy(() -> shipmentService.updateCodAmount(40L, new BigDecimal("150.00")))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> shipmentService.updateCodAmount(41L, new BigDecimal("250.00")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void repriceShipment_shouldRecalculateNullPriceAndRejectPaid() {
        var priceClient = mock(com.smartlogistics.shipment.client.ShipmentPriceClient.class);
        org.springframework.test.util.ReflectionTestUtils.setField(shipmentService, "prices", priceClient);
        Parcel parcel = Parcel.builder().id(1L).weightKg(3.0).volumeM3(0.05).billableWeightKg(new BigDecimal("3.00")).build();
        Shipment missingPrice = Shipment.builder()
                .id(42L).trackingCode("SL-REPRICE").clientId(1L)
                .originAddress("Casa").destinationAddress("Rabat")
                .priority(Priority.STANDARD).status(ShipmentStatus.CREATED)
                .paymentMode(PaymentMode.PREPAID).shippingFeeStatus(PaymentStatus.UNPAID)
                .totalBillableWeightKg(new BigDecimal("3.00")).parcels(List.of(parcel))
                .estimatedDelivery(LocalDate.now().plusDays(2)).createdAt(LocalDateTime.now())
                .build();
        when(shipmentRepository.findById(42L)).thenReturn(Optional.of(missingPrice));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(priceClient.price(any())).thenReturn(new BigDecimal("49.50"));

        ShipmentResponse repriced = shipmentService.repriceShipment(42L);
        assertThat(repriced.shippingPrice()).isEqualByComparingTo("49.50");

        missingPrice.applyShippingFeeStatus(PaymentStatus.PAID);
        assertThatThrownBy(() -> shipmentService.repriceShipment(42L))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cancelShipment_shouldEmitCancelledRoutingKeyWhenShippingFeeIsPaid() {
        Shipment paid = Shipment.builder()
                .id(43L).trackingCode("SL-CANCEL-PAID").clientId(1L)
                .originAddress("Casa").destinationAddress("Rabat")
                .priority(Priority.STANDARD).status(ShipmentStatus.CREATED)
                .paymentMode(PaymentMode.PREPAID).shippingFeeStatus(PaymentStatus.PAID)
                .paymentStatus(PaymentStatus.PAID).estimatedDelivery(LocalDate.now().plusDays(2))
                .createdAt(LocalDateTime.now()).build();
        when(shipmentRepository.findById(43L)).thenReturn(Optional.of(paid));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));
        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);

        shipmentService.cancelShipment(43L, true);

        verify(outboxEventRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getRoutingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_CANCELLED);
    }

    @Test
    void rejectReturnRequest_shouldCancelReturnShipmentAndAllowReRequest() {
        Parcel origParcel = Parcel.builder().id(1L).weightKg(2.0).volumeM3(0.02).billableWeightKg(new BigDecimal("2.00")).build();
        Shipment original = Shipment.builder()
                .id(60L).trackingCode("SL-ORIG").clientId(5L).status(ShipmentStatus.DELIVERED)
                .originAddress("Casa Hub").destinationAddress("Rabat Dest").priority(Priority.STANDARD)
                .parcels(List.of(origParcel)).estimatedDelivery(LocalDate.now()).createdAt(LocalDateTime.now()).build();
        Parcel retParcel = Parcel.builder().id(2L).returnedFromParcelId(1L).weightKg(2.0).volumeM3(0.02).build();
        Shipment retShipment = Shipment.builder()
                .id(61L).trackingCode("SL-RET").clientId(5L).status(ShipmentStatus.CREATED)
                .parcels(new java.util.ArrayList<>(List.of(retParcel))).estimatedDelivery(LocalDate.now()).createdAt(LocalDateTime.now()).build();
        ReturnRequest rma = ReturnRequest.builder()
                .id(70L).originalShipmentId(60L).returnShipmentId(61L).reason("Mauvais article")
                .status(ReturnStatus.REQUESTED).createdAt(LocalDateTime.now()).build();

        when(returnRequestRepository.findById(70L)).thenReturn(Optional.of(rma));
        when(returnRequestRepository.save(any(ReturnRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(shipmentRepository.findById(61L)).thenReturn(Optional.of(retShipment));
        when(shipmentRepository.lockShipment(60L)).thenReturn(Optional.of(original));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(clientIntegrationService.getClientById(5L)).thenReturn(new ClientDto(5L, "Client", "client@test.ma", "+212600000000", true));

        ReturnRequestResponse rejected = shipmentService.rejectReturnRequest(70L, "Hors délai");
        assertThat(rejected.status()).isEqualTo(ReturnStatus.REJECTED);
        assertThat(rejected.rejectionReason()).isEqualTo("Hors délai");
        assertThat(retShipment.getStatus()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(retParcel.getReturnedFromParcelId()).isNull();

        when(returnRequestRepository.findByOriginalShipmentIdOrderByCreatedAtDesc(60L)).thenReturn(List.of(rma));
        ReturnRequestResponse recreated = shipmentService.createReturnRequest(60L, "Nouvelle demande");
        assertThat(recreated.status()).isEqualTo(ReturnStatus.REQUESTED);
    }

    @Test
    void bulkImportCsv_shouldRejectMoreThan500RowsBeforeCreatingAnyShipment() {
        StringBuilder csv = new StringBuilder("clientId,origin,dest,priority,weightKg,volumeM3\n");
        for (int i = 0; i < 501; i++) {
            csv.append("1,Casa,Rabat,STANDARD,1.0,0.01\n");
        }
        MockMultipartFile file = new MockMultipartFile("file", "big.csv", "text/csv",
                csv.toString().getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> shipmentService.bulkImportCsv(file))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("500");
        verify(shipmentRepository, never()).save(any());
    }

    @Test
    void markLostAndRejectFailedToCancelled() {
        Parcel lostParcel = Parcel.builder().id(1L).anomaly("LOST").build();
        Shipment inTransit = Shipment.builder()
                .id(90L).trackingCode("SL-LOST-90").clientId(1L).status(ShipmentStatus.IN_TRANSIT)
                .parcels(List.of(lostParcel)).estimatedDelivery(LocalDate.now()).createdAt(LocalDateTime.now()).build();
        when(shipmentRepository.findById(90L)).thenReturn(Optional.of(inTransit));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));
        ShipmentResponse lost = shipmentService.markLost(90L);
        assertThat(lost.status()).isEqualTo(ShipmentStatus.LOST);

        Shipment failed = Shipment.builder()
                .id(91L).trackingCode("SL-FAIL-91").clientId(1L).status(ShipmentStatus.FAILED)
                .estimatedDelivery(LocalDate.now()).createdAt(LocalDateTime.now()).build();
        when(shipmentRepository.findById(91L)).thenReturn(Optional.of(failed));
        when(statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(91L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> shipmentService.updateStatus(91L, ShipmentStatus.CANCELLED))
                .isInstanceOf(InvalidStatusTransitionException.class);
    }
}
