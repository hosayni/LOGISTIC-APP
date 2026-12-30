package com.smartlogistics.shipment.integration;

import com.smartlogistics.shipment.client.ClientIntegrationService;
import com.smartlogistics.shipment.client.ShipmentPriceClient;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.controller.ParcelOperations;
import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.BusinessRuleException;
import com.smartlogistics.shipment.messaging.PaymentConfirmedListener;
import com.smartlogistics.shipment.repository.*;
import com.smartlogistics.shipment.service.ShipmentService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.smartlogistics.shipment.entity.ShipmentStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false",
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:workflow_it;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.task.scheduling.enabled=false"
})
@Transactional
class ShipmentWorkflowIntegrationTest {

    @Autowired private ShipmentService shipmentService;
    @Autowired private ParcelOperations parcelOperations;
    @Autowired private PaymentConfirmedListener paymentListener;
    @Autowired private ShipmentRepository shipmentRepository;
    @Autowired private ShipmentStatusHistoryRepository historyRepository;
    @Autowired private OutboxEventRepository outboxRepository;
    @Autowired private EntityManager em;

    @MockitoBean private ClientIntegrationService clientIntegrationService;
    @MockitoBean private ShipmentPriceClient priceClient;
    @MockitoBean private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void setupMocks() {
        when(clientIntegrationService.getClientById(anyLong()))
                .thenReturn(new ClientDto(1L, "Client IT", "client@it.ma", "+212600000001", true));
        when(priceClient.price(any())).thenReturn(new BigDecimal("40.00"));
    }

    private ShipmentResponse createPrepaid() {
        return shipmentService.createShipment(new ShipmentRequest(
                1L, "Casa Hub", "Rabat Dest", Priority.STANDARD, LocalDate.now().plusDays(2),
                List.of(new ParcelRequest(2.0, 0.05, false)), PaymentMode.PREPAID, null));
    }

    private ShipmentResponse createCod(String amount) {
        return shipmentService.createShipment(new ShipmentRequest(
                1L, "Casa Hub", "Rabat Dest", Priority.STANDARD, LocalDate.now().plusDays(2),
                List.of(new ParcelRequest(2.0, 0.05, false)), PaymentMode.COD, new BigDecimal(amount)));
    }

    @Test
    void fullPrepaidLifecycle_createPayReserveScanDeliver() {
        ShipmentResponse created = createPrepaid();
        assertThat(created.status()).isEqualTo(CREATED);
        assertThat(created.shippingFeeStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(created.codStatus()).isEqualTo(PaymentStatus.NOT_APPLICABLE);

        long parcelId = created.parcels().get(0).id();
        assertThatThrownBy(() -> parcelOperations.reserve(new ParcelOperations.Manifest(1L, 10L, List.of(created.id()), "CASA-01", null)))
                .isInstanceOf(BusinessRuleException.class);

        paymentListener.onPaymentEvent(Map.of("shipmentId", created.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));
        parcelOperations.reserve(new ParcelOperations.Manifest(1L, 10L, List.of(created.id()), "CASA-01", null));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "RECEIVE", "CASA-01", 1L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "LOAD", "CASA-01", 1L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "DELIVERY_SCAN", "CASA-01", 1L), 10L, "DRIVER");
        ShipmentResponse delivered = shipmentService.updateStatus(created.id(), DELIVERED);

        assertThat(delivered.status()).isEqualTo(DELIVERED);
        assertThat(historyRepository.findByShipmentIdOrderByOccurredAtAsc(created.id()))
                .extracting(ShipmentStatusHistory::getNewStatus)
                .containsExactly(CREATED, ASSIGNED, PICKED_UP, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED);
        assertThat(outboxRepository.findAll().stream()
                .filter(e -> created.id().equals(e.getAggregateId()))
                .map(OutboxEvent::getRoutingKey))
                .contains(RabbitMQConfig.ROUTING_KEY_CREATED, RabbitMQConfig.ROUTING_KEY_DELIVERED);
    }

    @Test
    void codLifecycle_shippingFeeAndInvoiceDoNotMarkCodPaid() {
        ShipmentResponse created = createCod("250.00");
        assertThat(created.shippingFeeStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(created.codStatus()).isEqualTo(PaymentStatus.UNPAID);

        paymentListener.onPaymentEvent(Map.of("shipmentId", created.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));
        paymentListener.onPaymentEvent(Map.of("shipmentId", created.id(), "purpose", "INVOICE", "status", "PAID"));
        Shipment afterFee = shipmentRepository.findById(created.id()).orElseThrow();
        assertThat(afterFee.effectiveShippingFeeStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(afterFee.effectiveCodStatus()).isEqualTo(PaymentStatus.UNPAID);

        paymentListener.onPaymentEvent(Map.of("shipmentId", created.id(), "purpose", "COD", "status", "PAID"));
        Shipment afterCod = shipmentRepository.findById(created.id()).orElseThrow();
        assertThat(afterCod.effectiveCodStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void failureAndRetryLifecycle_thenHubTransfer() {
        ShipmentResponse created = createPrepaid();
        long parcelId = created.parcels().get(0).id();
        paymentListener.onPaymentEvent(Map.of("shipmentId", created.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));

        // Hub transfer first: CASA-01 -> RABAT-01
        parcelOperations.reserve(new ParcelOperations.Manifest(10L, 2L, List.of(created.id()), "CASA-01", "RABAT-01"));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "RECEIVE", "CASA-01", 10L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "LOAD", "CASA-01", 10L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "HUB_RECEIVE", "RABAT-01", 10L), 1L, "ADMIN");
        assertThat(shipmentRepository.findById(created.id()).orElseThrow().getStatus()).isEqualTo(AT_HUB);

        // Second leg delivery fails then retries
        parcelOperations.reserve(new ParcelOperations.Manifest(11L, 3L, List.of(created.id()), "RABAT-01", null));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "LOAD", "RABAT-01", 11L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "DELIVERY_SCAN", "RABAT-01", 11L), 3L, "DRIVER");
        shipmentService.updateStatus(created.id(), new StatusUpdateRequest(FAILED, "CUSTOMER_ABSENT", null, null, LocalDate.now()), null);
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "RECEIVE", "RABAT-01", 11L), 1L, "ADMIN");
        parcelOperations.reserve(new ParcelOperations.Manifest(12L, 3L, List.of(created.id()), "RABAT-01", null));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "LOAD", "RABAT-01", 12L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "DELIVERY_SCAN", "RABAT-01", 12L), 3L, "DRIVER");
        assertThat(shipmentService.updateStatus(created.id(), DELIVERED).status()).isEqualTo(DELIVERED);
    }

    @Test
    void refusalReturnAndRmaApproveRejectLifecycle() {
        ShipmentResponse created = createPrepaid();
        long parcelId = created.parcels().get(0).id();
        paymentListener.onPaymentEvent(Map.of("shipmentId", created.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));
        parcelOperations.reserve(new ParcelOperations.Manifest(20L, 4L, List.of(created.id()), "CASA-01", null));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "RECEIVE", "CASA-01", 20L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "LOAD", "CASA-01", 20L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "DELIVERY_SCAN", "CASA-01", 20L), 4L, "DRIVER");
        shipmentService.updateStatus(created.id(), RETURN_IN_PROGRESS);
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "RETURN_RECEIVE", "CASA-01", 20L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + parcelId, "RETURN_HANDOVER", "CASA-01", 20L), 1L, "ADMIN");
        assertThat(shipmentRepository.findById(created.id()).orElseThrow().getStatus()).isEqualTo(RETURNED);

        // RMA reject -> re-request -> approve (feeExempt) -> reserve
        ShipmentResponse delivered = createPrepaid();
        paymentListener.onPaymentEvent(Map.of("shipmentId", delivered.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));
        long dp = delivered.parcels().get(0).id();
        parcelOperations.reserve(new ParcelOperations.Manifest(21L, 4L, List.of(delivered.id()), "CASA-01", null));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + dp, "RECEIVE", "CASA-01", 21L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + dp, "LOAD", "CASA-01", 21L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + dp, "DELIVERY_SCAN", "CASA-01", 21L), 4L, "DRIVER");
        shipmentService.updateStatus(delivered.id(), DELIVERED);

        ReturnRequestResponse first = shipmentService.createReturnRequest(delivered.id(), "Endommagé");
        ReturnRequestResponse rejected = shipmentService.rejectReturnRequest(first.id(), "Photo manquante");
        assertThat(rejected.status()).isEqualTo(ReturnStatus.REJECTED);
        ReturnRequestResponse second = shipmentService.createReturnRequest(delivered.id(), "Avec photo");
        shipmentService.approveReturnRequest(second.id());
        Shipment returnSh = shipmentRepository.findById(second.returnShipmentId()).orElseThrow();
        assertThat(returnSh.isFeeExempt()).isTrue();
        assertThat(returnSh.getRecipientEmail()).isEqualTo("client@it.ma");
        parcelOperations.reserve(new ParcelOperations.Manifest(22L, 4L, List.of(returnSh.getId()), "CASA-01", null));
        assertThat(shipmentRepository.findById(returnSh.getId()).orElseThrow().getStatus()).isEqualTo(ASSIGNED);
    }

    @Test
    void paidCancellationEmitsRefundEventAndInTransitReleaseIsRefused() {
        ShipmentResponse paid = createPrepaid();
        paymentListener.onPaymentEvent(Map.of("shipmentId", paid.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));
        ShipmentResponse cancelled = shipmentService.cancelShipment(paid.id(), true);
        assertThat(cancelled.status()).isEqualTo(CANCELLED);
        assertThat(outboxRepository.findAll().stream()
                .filter(e -> paid.id().equals(e.getAggregateId()))
                .map(OutboxEvent::getRoutingKey))
                .contains(RabbitMQConfig.ROUTING_KEY_CANCELLED);

        ShipmentResponse moving = createPrepaid();
        long mp = moving.parcels().get(0).id();
        paymentListener.onPaymentEvent(Map.of("shipmentId", moving.id(), "purpose", "SHIPPING_FEE", "status", "PAID"));
        parcelOperations.reserve(new ParcelOperations.Manifest(30L, 5L, List.of(moving.id()), "CASA-01", null));
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + mp, "RECEIVE", "CASA-01", 30L), 1L, "ADMIN");
        parcelOperations.scan(new ParcelOperations.Scan(UUID.randomUUID(), "PCL-" + mp, "LOAD", "CASA-01", 30L), 1L, "ADMIN");
        em.flush();
        assertThatThrownBy(() -> parcelOperations.releaseAssignment(moving.id()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Signalez un incident");
    }
}
