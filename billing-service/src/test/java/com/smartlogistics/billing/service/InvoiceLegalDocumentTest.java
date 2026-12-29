package com.smartlogistics.billing.service;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.smartlogistics.billing.entity.Invoice;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InvoiceLegalDocumentTest {
    @Test void generatesPdfWithInvoiceNumberReferenceFooterAndTaxBreakdown() throws IOException {
        Invoice invoice = new Invoice();
        invoice.invoiceNumber = "FAC-2026-000001";
        invoice.issuedAt = LocalDateTime.of(2026, 1, 2, 10, 0);
        invoice.dueDate = LocalDate.of(2026, 3, 3);
        invoice.sellerIce = "123456789012345";
        invoice.sellerIf = "IF-1";
        invoice.sellerRc = "RC-1";
        invoice.totalHt = new BigDecimal("100.00");
        invoice.vatAmount20 = new BigDecimal("20.00");
        invoice.vatAmount10 = BigDecimal.ZERO;
        invoice.vatAmount = new BigDecimal("20.00");
        invoice.totalTtc = new BigDecimal("120.00");

        String ref = InvoicePdfService.resolvePdfReference(invoice);
        assertEquals("PDF-FAC-2026-000001-1", ref);
        assertEquals("REF:PDF-FAC-2026-000001-1|INV:FAC-2026-000001|TTC:120.00 MAD",
                InvoicePdfService.buildQrPayload(invoice, ref));

        byte[] pdf = new InvoicePdfService().generate(invoice, List.of());
        assertTrue(new String(pdf, 0, 8, StandardCharsets.ISO_8859_1).startsWith("%PDF-"));

        try (PdfReader reader = new PdfReader(pdf)) {
            assertEquals(1, reader.getNumberOfPages());
            String pageText = new PdfTextExtractor(reader).getTextFromPage(1);
            assertTrue(pageText.contains("Réf. PDF : PDF-FAC-2026-000001-1"));
            assertTrue(pageText.contains("FAC-2026-000001"));
        }
    }

    @Test void generatesCreditNoteReferenceForAvoir() {
        Invoice credit = new Invoice();
        credit.documentType = Invoice.DocumentType.CREDIT_NOTE;
        credit.invoiceNumber = "AVO-2026-000002";
        credit.totalTtc = new BigDecimal("-120.00");
        assertEquals("PDF-AVO-2026-000002-1", InvoicePdfService.resolvePdfReference(credit));
    }

    @Test void preventsMutationOfAlreadyIssuedInvoice() {
        Invoice invoice = new Invoice();
        invoice.status = Invoice.Status.ISSUED;
        invoice.rememberLoadedStatus();
        assertThrows(IllegalStateException.class, invoice::preventIssuedChanges);
        assertThrows(IllegalStateException.class, invoice::preventIssuedRemoval);
    }
}
