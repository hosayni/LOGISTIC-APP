package com.smartlogistics.billing.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.*;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SandboxPaymentWebhookServiceTest {
    private final ProcessedWebhookEventRepository events=mock(ProcessedWebhookEventRepository.class);
    private final InvoiceRepository invoices=mock(InvoiceRepository.class);
    private final SandboxPaymentWebhookService service=new SandboxPaymentWebhookService(events, invoices, new ObjectMapper(), "test-secret");

    @Test void verifiesRawBodySignatureAndReturnsDuplicateWithoutReprocessing() throws Exception {
        byte[] body=new ObjectMapper().writeValueAsBytes(Map.of("eventId", "evt-1", "invoiceId", 7, "amount", 0, "sandbox", true));
        when(events.insertIfAbsent("evt-1")).thenReturn(0);
        assertFalse(service.accept(body, service.sign(body)));
        assertThrows(IllegalArgumentException.class, () -> service.accept(body, "00"));
        verifyNoInteractions(invoices);
    }

    @Test void signedSandboxEventConfirmsIssuedInvoice() throws Exception {
        byte[] body=new ObjectMapper().writeValueAsBytes(Map.of("eventId", "evt-2", "invoiceId", 8, "amount", 0, "sandbox", true));
        Invoice invoice=new Invoice(); invoice.id=8L; invoice.status=Invoice.Status.ISSUED;
        when(events.insertIfAbsent("evt-2")).thenReturn(1);
        when(invoices.findForUpdate(8L)).thenReturn(Optional.of(invoice));
        when(invoices.save(invoice)).thenReturn(invoice);
        assertTrue(service.accept(body, service.sign(body)));
        assertEquals(Invoice.Status.PAID, invoice.status);
        assertNotNull(invoice.paidAt);
    }
}
