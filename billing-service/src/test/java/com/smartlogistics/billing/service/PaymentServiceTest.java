package com.smartlogistics.billing.service;

import com.smartlogistics.billing.client.ShipmentInfoClient;
import com.smartlogistics.billing.config.RabbitMQConfig;
import com.smartlogistics.billing.dto.PaymentDtos.*;
import com.smartlogistics.billing.entity.Payment;
import com.smartlogistics.billing.repository.InvoiceRepository;
import com.smartlogistics.billing.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PaymentServiceTest {

    private PaymentRepository payments;
    private InvoiceRepository invoices;
    private ShipmentInfoClient shipmentClient;
    private CodLedgerService codLedger;
    private RabbitTemplate rabbitTemplate;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        payments = mock(PaymentRepository.class);
        invoices = mock(InvoiceRepository.class);
        shipmentClient = mock(ShipmentInfoClient.class);
        codLedger = mock(CodLedgerService.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        service = new PaymentService(payments, invoices, shipmentClient, codLedger, new MockPaymentProvider(), rabbitTemplate, true, 24);
        when(payments.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.id == null) p.id = 10L;
            return p;
        });
    }

    @Test
    void initiateUsesServerComputedAmountAndIsIdempotent() {
        when(shipmentClient.findById(5L)).thenReturn(Optional.of(
                new ShipmentInfoClient.ShipmentBillingInfo(5L, "SL-5", 7L, "PREPAID", new BigDecimal("85.50"), null, "UNPAID")));
        when(payments.findByIdempotencyKey("idem-1")).thenReturn(Optional.empty());
        when(payments.existsByShipmentIdAndPurposeAndStatus(5L, Payment.Purpose.SHIPPING_FEE, Payment.Status.PAID)).thenReturn(false);

        PaymentResponse created = service.initiate(
                new InitiatePaymentRequest(5L, null, Payment.PayerType.SENDER, Payment.Purpose.SHIPPING_FEE, "idem-1", false),
                "CLIENT", 7L);

        assertThat(created.amount()).isEqualByComparingTo("85.50");
        assertThat(created.status()).isEqualTo(Payment.Status.PENDING);
        assertThat(created.simulationMode()).isTrue();

        Payment persisted = new Payment();
        persisted.id = 10L;
        persisted.clientId = 7L;
        persisted.amount = new BigDecimal("85.50");
        persisted.status = Payment.Status.PENDING;
        when(payments.findByIdempotencyKey("idem-1")).thenReturn(Optional.of(persisted));

        PaymentResponse replay = service.initiate(
                new InitiatePaymentRequest(5L, null, Payment.PayerType.SENDER, Payment.Purpose.SHIPPING_FEE, "idem-1", false),
                "CLIENT", 7L);
        assertThat(replay.id()).isEqualTo(10L);
        verify(payments, times(1)).save(any());
    }

    @Test
    void simulateCodSuccessRecordsOnlineCustodyAndPublishesEvent() {
        Payment p = new Payment();
        p.id = 20L;
        p.shipmentId = 9L;
        p.trackingCode = "SL-COD-9";
        p.clientId = 3L;
        p.purpose = Payment.Purpose.COD;
        p.payerType = Payment.PayerType.RECIPIENT;
        p.amount = new BigDecimal("300.00");
        p.currency = "MAD";
        p.status = Payment.Status.PENDING;
        p.publicToken = "tok-abc";
        p.expiresAt = Instant.now().plusSeconds(3600);
        when(payments.findByPublicToken("tok-abc")).thenReturn(Optional.of(p));

        PublicPaymentResponse res = service.simulatePublicOutcome("tok-abc", true);

        assertThat(res.status()).isEqualTo(Payment.Status.PAID);
        assertThat(res.providerReference()).startsWith("SIM-");
        verify(codLedger).recordOnlineCodPayment("SL-COD-9", 9L, new BigDecimal("300.00"));
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_NOTIFICATIONS), eq("payment.confirmed"), captor.capture());
        assertThat(captor.getValue().get("status")).isEqualTo("PAID");
        assertThat(captor.getValue().get("shipmentId")).isEqualTo(9L);
    }

    @Test
    void doublePaymentAndExpiredLinksAreRejected() {
        Payment paid = new Payment();
        paid.id = 1L;
        paid.status = Payment.Status.PAID;
        paid.clientId = 7L;
        when(payments.findById(1L)).thenReturn(Optional.of(paid));
        assertThatThrownBy(() -> service.simulateOutcome(1L, true, "CLIENT", 7L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        Payment expired = new Payment();
        expired.id = 2L;
        expired.status = Payment.Status.PENDING;
        expired.publicToken = "old";
        expired.expiresAt = Instant.now().minusSeconds(60);
        when(payments.findByPublicToken("old")).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.simulatePublicOutcome("old", true))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.GONE);
        assertThat(expired.status).isEqualTo(Payment.Status.EXPIRED);
    }

    @Test
    void refundIsAdminOnlyAndPublishesRefundedStatus() {
        Payment paid = new Payment();
        paid.id = 30L;
        paid.shipmentId = 9L;
        paid.status = Payment.Status.PAID;
        paid.purpose = Payment.Purpose.SHIPPING_FEE;
        paid.amount = new BigDecimal("50.00");
        paid.currency = "MAD";
        when(payments.findById(30L)).thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> service.refund(30L, "CLIENT"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        PaymentResponse refunded = service.refund(30L, "ADMIN");
        assertThat(refunded.status()).isEqualTo(Payment.Status.REFUNDED);
        verify(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_NOTIFICATIONS), eq("payment.confirmed"), any(Map.class));
    }

    @Test
    void simulationDisabledRejectsInitiation() {
        PaymentService disabled = new PaymentService(payments, invoices, shipmentClient, codLedger, new MockPaymentProvider(), rabbitTemplate, false, 24);
        assertThatThrownBy(() -> disabled.initiate(
                new InitiatePaymentRequest(1L, null, Payment.PayerType.SENDER, Payment.Purpose.SHIPPING_FEE, "k", false),
                "ADMIN", null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void rejectsShippingFeeOnCodShipment() {
        when(payments.findByIdempotencyKey("cod-fee")).thenReturn(Optional.empty());
        when(payments.existsByShipmentIdAndPurposeAndStatus(11L, Payment.Purpose.SHIPPING_FEE, Payment.Status.PAID)).thenReturn(false);
        when(shipmentClient.findById(11L)).thenReturn(Optional.of(
                new ShipmentInfoClient.ShipmentBillingInfo(11L, "SL-11", 7L, "COD", new BigDecimal("45.00"), new BigDecimal("300.00"), "UNPAID")));

        assertThatThrownBy(() -> service.initiate(
                new InitiatePaymentRequest(11L, null, Payment.PayerType.SENDER, Payment.Purpose.SHIPPING_FEE, "cod-fee", false),
                "CLIENT", 7L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void invoicePaymentUsesInvoiceShipmentIdAndRejectsMismatch() {
        com.smartlogistics.billing.entity.Invoice inv = new com.smartlogistics.billing.entity.Invoice();
        inv.id = 55L;
        inv.shipmentId = 100L;
        inv.clientId = 7L;
        inv.status = com.smartlogistics.billing.entity.Invoice.Status.ISSUED;
        inv.totalTtc = new BigDecimal("120.00");
        when(payments.findByIdempotencyKey("inv-mismatch")).thenReturn(Optional.empty());
        when(payments.findByIdempotencyKey("inv-ok")).thenReturn(Optional.empty());
        when(invoices.findById(55L)).thenReturn(Optional.of(inv));
        when(shipmentClient.findById(100L)).thenReturn(Optional.of(
                new ShipmentInfoClient.ShipmentBillingInfo(100L, "SL-100", 7L, "PREPAID", new BigDecimal("100.00"), null, "UNPAID")));

        assertThatThrownBy(() -> service.initiate(
                new InitiatePaymentRequest(999L, 55L, Payment.PayerType.SENDER, Payment.Purpose.INVOICE, "inv-mismatch", false),
                "CLIENT", 7L))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        PaymentResponse created = service.initiate(
                new InitiatePaymentRequest(null, 55L, Payment.PayerType.SENDER, Payment.Purpose.INVOICE, "inv-ok", false),
                "CLIENT", 7L);
        assertThat(created.shipmentId()).isEqualTo(100L);
    }

    @Test
    void refundPaidShippingFeesIsIdempotentOnCancellation() {
        Payment paid = new Payment();
        paid.id = 80L;
        paid.shipmentId = 123L;
        paid.purpose = Payment.Purpose.SHIPPING_FEE;
        paid.status = Payment.Status.PAID;
        paid.amount = new BigDecimal("60.00");
        paid.currency = "MAD";
        when(payments.findByShipmentIdAndPurposeAndStatus(123L, Payment.Purpose.SHIPPING_FEE, Payment.Status.PAID))
                .thenReturn(java.util.List.of(paid))
                .thenReturn(java.util.List.of());

        assertThat(service.refundPaidShippingFeesForShipment(123L)).isEqualTo(1);
        assertThat(paid.status).isEqualTo(Payment.Status.REFUNDED);
        assertThat(service.refundPaidShippingFeesForShipment(123L)).isEqualTo(0);
        verify(rabbitTemplate, times(1)).convertAndSend(eq(RabbitMQConfig.EXCHANGE_NOTIFICATIONS), eq("payment.confirmed"), any(Map.class));
    }
}
