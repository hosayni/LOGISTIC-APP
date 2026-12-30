package com.smartlogistics.billing.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.billing.client.ShipmentInfoClient;
import com.smartlogistics.billing.config.RabbitMQConfig;
import com.smartlogistics.billing.entity.Payment;
import com.smartlogistics.billing.entity.PaymentOutboxEvent;
import com.smartlogistics.billing.repository.InvoiceRepository;
import com.smartlogistics.billing.repository.PaymentOutboxRepository;
import com.smartlogistics.billing.repository.PaymentRepository;
import com.smartlogistics.billing.service.CodLedgerService;
import com.smartlogistics.billing.service.MockPaymentProvider;
import com.smartlogistics.billing.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PaymentOutboxRelayTest {

    @Test
    void relaysDueEventAndMarksPublished() {
        PaymentOutboxRepository repo = mock(PaymentOutboxRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        ObjectMapper mapper = new ObjectMapper();

        PaymentOutboxEvent event = new PaymentOutboxEvent();
        event.id = UUID.randomUUID();
        event.paymentId = 10L;
        event.shipmentId = 5L;
        event.routingKey = PaymentService.ROUTING_KEY_PAYMENT_CONFIRMED;
        event.payloadJson = "{\"shipmentId\":5,\"status\":\"PAID\",\"purpose\":\"SHIPPING_FEE\"}";
        event.status = PaymentOutboxEvent.Status.PENDING;
        event.createdAt = Instant.now();

        when(repo.findDueEvents(eq(PaymentOutboxEvent.Status.PENDING), any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(event));

        PaymentOutboxRelay relay = new PaymentOutboxRelay(repo, rabbit, mapper);
        relay.relayPendingEvents();

        verify(rabbit).convertAndSend(
                eq(RabbitMQConfig.EXCHANGE_NOTIFICATIONS),
                eq(PaymentService.ROUTING_KEY_PAYMENT_CONFIRMED),
                any(Map.class));
        assertThat(event.status).isEqualTo(PaymentOutboxEvent.Status.PUBLISHED);
        assertThat(event.publishedAt).isNotNull();
        assertThat(event.lastError).isNull();
        verify(repo).save(event);
    }

    @Test
    void appliesBackoffWhenRabbitIsDownAndFailsAfter24Hours() {
        PaymentOutboxRepository repo = mock(PaymentOutboxRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        ObjectMapper mapper = new ObjectMapper();

        doThrow(new RuntimeException("Broker down"))
                .when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class));

        PaymentOutboxEvent recent = new PaymentOutboxEvent();
        recent.id = UUID.randomUUID();
        recent.routingKey = PaymentService.ROUTING_KEY_PAYMENT_CONFIRMED;
        recent.payloadJson = "{\"shipmentId\":5,\"status\":\"PAID\"}";
        recent.status = PaymentOutboxEvent.Status.PENDING;
        recent.createdAt = Instant.now();

        PaymentOutboxRelay relay = new PaymentOutboxRelay(repo, rabbit, mapper);
        relay.publishSingle(recent);

        assertThat(recent.status).isEqualTo(PaymentOutboxEvent.Status.PENDING);
        assertThat(recent.retryCount).isEqualTo(1);
        assertThat(recent.nextAttemptAt).isAfter(Instant.now().plusSeconds(20));
        assertThat(recent.lastError).contains("Broker down");

        recent.createdAt = Instant.now().minusSeconds(25 * 3600);
        relay.publishSingle(recent);
        assertThat(recent.status).isEqualTo(PaymentOutboxEvent.Status.FAILED);
    }

    @Test
    void paymentServicePersistsOutboxEventInsteadOfDirectPublish() {
        PaymentRepository payments = mock(PaymentRepository.class);
        InvoiceRepository invoices = mock(InvoiceRepository.class);
        ShipmentInfoClient shipmentClient = mock(ShipmentInfoClient.class);
        CodLedgerService codLedger = mock(CodLedgerService.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        PaymentOutboxRepository outbox = mock(PaymentOutboxRepository.class);

        PaymentService service = new PaymentService(
                payments, invoices, shipmentClient, codLedger, new MockPaymentProvider(),
                rabbit, outbox, new ObjectMapper(), true, 24);

        Payment p = new Payment();
        p.id = 99L;
        p.shipmentId = 12L;
        p.clientId = 3L;
        p.trackingCode = "SL-12";
        p.purpose = Payment.Purpose.SHIPPING_FEE;
        p.payerType = Payment.PayerType.SENDER;
        p.amount = new BigDecimal("50.00");
        p.status = Payment.Status.PENDING;
        p.expiresAt = Instant.now().plusSeconds(3600);

        when(payments.findById(99L)).thenReturn(Optional.of(p));
        when(payments.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payments.existsByShipmentIdAndPurposeAndStatus(12L, Payment.Purpose.SHIPPING_FEE, Payment.Status.PAID))
                .thenReturn(false);

        service.simulateOutcome(99L, true, "ADMIN", null);

        ArgumentCaptor<PaymentOutboxEvent> captor = ArgumentCaptor.forClass(PaymentOutboxEvent.class);
        verify(outbox).save(captor.capture());
        verifyNoInteractions(rabbit);
        assertThat(captor.getValue().routingKey).isEqualTo(PaymentService.ROUTING_KEY_PAYMENT_CONFIRMED);
        assertThat(captor.getValue().payloadJson).contains("\"eventId\"").contains("\"purpose\":\"SHIPPING_FEE\"");
        assertThat(captor.getValue().status).isEqualTo(PaymentOutboxEvent.Status.PENDING);
    }
}
