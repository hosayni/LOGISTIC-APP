package com.smartlogistics.shipment.messaging;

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
        Shipment shipment = Shipment.builder().id(12L).paymentStatus(PaymentStatus.UNPAID).build();
        when(repo.findById(12L)).thenReturn(Optional.of(shipment));

        PaymentConfirmedListener listener = new PaymentConfirmedListener(repo);
        listener.onPaymentEvent(Map.of("shipmentId", 12, "status", "PAID"));
        assertEquals(PaymentStatus.PAID, shipment.getPaymentStatus());
        verify(repo).save(shipment);

        listener.onPaymentEvent(Map.of("shipmentId", 12L, "status", "REFUNDED"));
        assertEquals(PaymentStatus.REFUNDED, shipment.getPaymentStatus());
        verify(repo, times(2)).save(shipment);
    }
}
