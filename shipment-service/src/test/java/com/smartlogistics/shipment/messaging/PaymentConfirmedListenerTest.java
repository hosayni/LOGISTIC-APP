package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.PaymentStatus;
import com.smartlogistics.shipment.entity.Shipment;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PaymentConfirmedListenerTest {

    @Test
    void updatesShipmentPaymentStatusOnPaidAndRefundedEvents() {
        ShipmentRepository repo = mock(ShipmentRepository.class);
        Shipment shipment = Shipment.builder().id(12L).paymentMode(PaymentMode.PREPAID).paymentStatus(PaymentStatus.UNPAID).build();
        when(repo.findById(12L)).thenReturn(Optional.of(shipment));

        PaymentConfirmedListener listener = new PaymentConfirmedListener(repo);
        listener.onPaymentEvent(Map.of("shipmentId", 12, "status", "PAID"));
        assertEquals(PaymentStatus.PAID, shipment.effectiveShippingFeeStatus());
        assertEquals(PaymentStatus.NOT_APPLICABLE, shipment.effectiveCodStatus());
        verify(repo).save(shipment);

        listener.onPaymentEvent(Map.of("shipmentId", 12L, "status", "REFUNDED"));
        assertEquals(PaymentStatus.REFUNDED, shipment.effectiveShippingFeeStatus());
        verify(repo, times(2)).save(shipment);
    }

    @Test
    void shippingFeeAndInvoiceNeverMarkCodAsPaid() {
        ShipmentRepository repo = mock(ShipmentRepository.class);
        Shipment codShipment = Shipment.builder()
                .id(42L)
                .paymentMode(PaymentMode.COD)
                .paymentStatus(PaymentStatus.UNPAID)
                .shippingFeeStatus(PaymentStatus.UNPAID)
                .codStatus(PaymentStatus.UNPAID)
                .build();
        when(repo.findById(42L)).thenReturn(Optional.of(codShipment));

        PaymentConfirmedListener listener = new PaymentConfirmedListener(repo);
        listener.onPaymentEvent(Map.of("shipmentId", 42L, "purpose", "SHIPPING_FEE", "status", "PAID"));
        assertEquals(PaymentStatus.PAID, codShipment.effectiveShippingFeeStatus());
        assertEquals(PaymentStatus.UNPAID, codShipment.effectiveCodStatus());
        assertEquals(PaymentStatus.UNPAID, codShipment.getPaymentStatus());

        listener.onPaymentEvent(Map.of("shipmentId", 42L, "purpose", "INVOICE", "status", "PAID"));
        assertEquals(PaymentStatus.UNPAID, codShipment.effectiveCodStatus());

        listener.onPaymentEvent(Map.of("shipmentId", 42L, "purpose", "COD", "status", "PAID"));
        assertEquals(PaymentStatus.PAID, codShipment.effectiveCodStatus());
        assertEquals(PaymentStatus.PAID, codShipment.getPaymentStatus());
    }

    @Test
    void ignoresDuplicateEventId() {
        ShipmentRepository repo = mock(ShipmentRepository.class);
        Shipment shipment = Shipment.builder()
                .id(77L)
                .paymentMode(PaymentMode.PREPAID)
                .paymentStatus(PaymentStatus.UNPAID)
                .shippingFeeStatus(PaymentStatus.UNPAID)
                .build();
        when(repo.findById(77L)).thenReturn(Optional.of(shipment));

        PaymentConfirmedListener listener = new PaymentConfirmedListener(repo);
        Map<String, Object> event = Map.of(
                "eventId", "evt-77-1",
                "paymentId", 500L,
                "shipmentId", 77L,
                "purpose", "SHIPPING_FEE",
                "status", "PAID"
        );
        listener.onPaymentEvent(event);
        listener.onPaymentEvent(event);

        assertEquals(PaymentStatus.PAID, shipment.effectiveShippingFeeStatus());
        verify(repo, times(1)).save(shipment);
    }
}
