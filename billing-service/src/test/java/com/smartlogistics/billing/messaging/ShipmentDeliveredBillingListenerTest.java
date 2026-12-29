package com.smartlogistics.billing.messaging;

import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.messaging.ShipmentDeliveredBillingListener.ShipmentDeliveredEvent;
import com.smartlogistics.billing.repository.InvoiceRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShipmentDeliveredBillingListenerTest {

    @Test
    void createsPendingInvoiceForDeliveredExpressShipment() {
        InvoiceRepository repo = mock(InvoiceRepository.class);
        when(repo.existsByShipmentIdAndDocumentType(42L, Invoice.DocumentType.INVOICE)).thenReturn(false);
        ShipmentDeliveredBillingListener listener = new ShipmentDeliveredBillingListener(repo);

        listener.onShipmentDelivered(new ShipmentDeliveredEvent(42L, "SL-EXPRESS42", 7L, "DELIVERED", "EXPRESS", new BigDecimal("68.25")));

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(repo).save(captor.capture());
        Invoice saved = captor.getValue();
        assertEquals("AUTO-SL-EXPRESS42", saved.invoiceNumber);
        assertEquals(42L, saved.shipmentId);
        assertEquals(7L, saved.clientId);
        assertEquals(new BigDecimal("68.25"), saved.amount);
        assertEquals(new BigDecimal("68.25"), saved.totalHt);
        assertEquals(new BigDecimal("13.65"), saved.vatAmount20);
        assertEquals(new BigDecimal("81.90"), saved.totalTtc);
        assertEquals(Invoice.Status.PENDING, saved.status);
    }

    @Test
    void missingPriceRequiresManualReview() {
        InvoiceRepository repo = mock(InvoiceRepository.class);
        var listener = new ShipmentDeliveredBillingListener(repo);
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.amqp.AmqpRejectAndDontRequeueException.class,
                () -> listener.onShipmentDelivered(new ShipmentDeliveredEvent(9L, "SL-9", 4L, "DELIVERED", "STANDARD", null)));
        verify(repo, never()).save(any());
    }

    @Test
    void skipsDuplicateDeliveredEvent() {
        InvoiceRepository repo = mock(InvoiceRepository.class);
        when(repo.existsByShipmentIdAndDocumentType(42L, Invoice.DocumentType.INVOICE)).thenReturn(true);
        ShipmentDeliveredBillingListener listener = new ShipmentDeliveredBillingListener(repo);

        listener.onShipmentDelivered(new ShipmentDeliveredEvent(42L, "SL-DUP42", 7L, "DELIVERED", "STANDARD", null));

        verify(repo, never()).save(any());
    }
}
