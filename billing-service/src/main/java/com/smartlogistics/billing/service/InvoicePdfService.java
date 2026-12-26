package com.smartlogistics.billing.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.smartlogistics.billing.entity.*;
import java.io.*;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class InvoicePdfService {
    public byte[] generate(Invoice invoice, List<InvoiceLineItem> lines) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 48, 48);
            PdfWriter.getInstance(document, output);
            document.open();
            document.add(new Paragraph(invoice.documentType == Invoice.DocumentType.CREDIT_NOTE ? "AVOIR" : "FACTURE",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("N° " + invoice.invoiceNumber));
            document.add(new Paragraph("Date d’émission : " + invoice.issuedAt.toLocalDate()));
            document.add(new Paragraph("Échéance : " + invoice.dueDate));
            document.add(new Paragraph("Vendeur — ICE : " + invoice.sellerIce + " | IF : " + invoice.sellerIf + " | RC : " + invoice.sellerRc));
            document.add(new Paragraph("Client — ICE : " + (invoice.clientIce == null ? "—" : invoice.clientIce)));
            if (invoice.originalInvoiceId != null) document.add(new Paragraph("Facture d’origine ID : " + invoice.originalInvoiceId));
            document.add(Chunk.NEWLINE);
            PdfPTable table = new PdfPTable(4); table.setWidthPercentage(100);
            table.setWidths(new float[]{5, 2, 2, 2});
            for (String heading : List.of("Désignation", "Quantité", "Prix HT", "Total HT"))
                table.addCell(new PdfPCell(new Phrase(heading, FontFactory.getFont(FontFactory.HELVETICA_BOLD))));
            for (InvoiceLineItem line : lines) {
                table.addCell(line.description); table.addCell(line.quantity.toPlainString());
                table.addCell(line.unitPrice.toPlainString()); table.addCell(line.lineTotalHt.toPlainString());
            }
            document.add(table);
            document.add(new Paragraph("Total HT : " + invoice.totalHt + " MAD"));
            document.add(new Paragraph("TVA 20% : " + invoice.vatAmount20 + " MAD"));
            document.add(new Paragraph("TVA 10% : " + invoice.vatAmount10 + " MAD"));
            document.add(new Paragraph("Total TVA : " + invoice.vatAmount + " MAD"));
            document.add(new Paragraph("Total TTC : " + invoice.totalTtc + " MAD", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12)));
            document.close();
            return output.toByteArray();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Unable to generate invoice PDF", e);
        }
    }
}
