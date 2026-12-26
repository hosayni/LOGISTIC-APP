package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.Invoice;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InvoiceLegalDocumentTest {
    @Test void generatesPdfWithInvoiceNumberAndTaxBreakdown() {
        Invoice invoice=new Invoice(); invoice.invoiceNumber="FAC-2026-000001";
        invoice.issuedAt=LocalDateTime.of(2026, 1, 2, 10, 0); invoice.dueDate=LocalDate.of(2026, 3, 3);
        invoice.sellerIce="123456789012345"; invoice.sellerIf="IF-1"; invoice.sellerRc="RC-1";
        invoice.totalHt=new java.math.BigDecimal("100.00"); invoice.vatAmount20=new java.math.BigDecimal("20.00");
        invoice.vatAmount10=java.math.BigDecimal.ZERO; invoice.vatAmount=new java.math.BigDecimal("20.00");
        invoice.totalTtc=new java.math.BigDecimal("120.00");
        byte[] pdf=new InvoicePdfService().generate(invoice, List.of());
        assertTrue(new String(pdf, 0, 8, java.nio.charset.StandardCharsets.ISO_8859_1).startsWith("%PDF-"));
    }

    @Test void preventsMutationOfAlreadyIssuedInvoice() {
        Invoice invoice=new Invoice(); invoice.status=Invoice.Status.ISSUED; invoice.rememberLoadedStatus();
        assertThrows(IllegalStateException.class, invoice::preventIssuedChanges);
        assertThrows(IllegalStateException.class, invoice::preventIssuedRemoval);
    }
}
