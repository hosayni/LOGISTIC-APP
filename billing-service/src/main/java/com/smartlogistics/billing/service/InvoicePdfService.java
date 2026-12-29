package com.smartlogistics.billing.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.smartlogistics.billing.entity.*;
import java.awt.Color;
import java.io.*;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class InvoicePdfService {
    public byte[] generate(Invoice invoice, List<InvoiceLineItem> lines) {
        String pdfReference = resolvePdfReference(invoice);
        String qrPayload = buildQrPayload(invoice, pdfReference);
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 48, 48);
            PdfWriter.getInstance(document, output);
            document.open();
            document.add(new Paragraph(invoice.documentType == Invoice.DocumentType.CREDIT_NOTE ? "AVOIR" : "FACTURE",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("N° " + invoice.invoiceNumber));
            document.add(new Paragraph("Réf. PDF : " + pdfReference));
            document.add(new Paragraph("Date d’émission : " + (invoice.issuedAt != null ? invoice.issuedAt.toLocalDate() : "—")));
            document.add(new Paragraph("Échéance : " + (invoice.dueDate != null ? invoice.dueDate : "—")));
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
            String displayCurrency = invoice.currency != null && !invoice.currency.isBlank() ? invoice.currency : "MAD";
            document.add(new Paragraph("Total HT : " + invoice.totalHt + " " + displayCurrency));
            document.add(new Paragraph("TVA 20% : " + invoice.vatAmount20 + " " + displayCurrency));
            document.add(new Paragraph("TVA 10% : " + invoice.vatAmount10 + " " + displayCurrency));
            document.add(new Paragraph("Total TVA : " + invoice.vatAmount + " " + displayCurrency));
            document.add(new Paragraph("Total TTC : " + invoice.totalTtc + " " + displayCurrency, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12)));

            byte[] qrPng = generateQrPng(qrPayload, 90, 90);
            PdfPTable footer = new PdfPTable(2);
            footer.setWidthPercentage(100);
            footer.setWidths(new float[]{75f, 25f});
            footer.setSpacingBefore(18f);

            Font refFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, new Color(56, 86, 35));
            Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);

            Paragraph footerText = new Paragraph();
            footerText.add(new Chunk("Réf. PDF : " + pdfReference + "\n", refFont));
            footerText.add(new Chunk("Document : " + (invoice.invoiceNumber != null ? invoice.invoiceNumber : "BROUILLON") + "\n", metaFont));
            footerText.add(new Chunk("SmartLogistics • Vérification QR CGI Art. 145", metaFont));

            PdfPCell textCell = new PdfPCell(footerText);
            textCell.setBorder(Rectangle.TOP);
            textCell.setPaddingTop(8f);
            textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            footer.addCell(textCell);

            Image qrImage = Image.getInstance(qrPng);
            qrImage.scaleToFit(76f, 76f);
            PdfPCell qrCell = new PdfPCell(qrImage);
            qrCell.setBorder(Rectangle.TOP);
            qrCell.setPaddingTop(8f);
            qrCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            qrCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            footer.addCell(qrCell);

            document.add(footer);
            document.close();
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate invoice PDF", e);
        }
    }

    public static String resolvePdfReference(Invoice invoice) {
        if (invoice.pdfReference != null && !invoice.pdfReference.isBlank()) {
            return invoice.pdfReference;
        }
        String number = invoice.invoiceNumber != null && !invoice.invoiceNumber.isBlank()
                ? invoice.invoiceNumber
                : ("INV-" + (invoice.id != null ? invoice.id : "DRAFT"));
        return "PDF-" + number + "-1";
    }

    public static String buildQrPayload(Invoice invoice, String pdfReference) {
        String number = invoice.invoiceNumber != null ? invoice.invoiceNumber : "";
        String total = invoice.totalTtc != null ? invoice.totalTtc.toPlainString() : "0.00";
        String currency = invoice.currency != null && !invoice.currency.isBlank() ? invoice.currency : "MAD";
        return "REF:" + pdfReference + "|INV:" + number + "|TTC:" + total + " " + currency;
    }

    private byte[] generateQrPng(String payload, int width, int height) throws Exception {
        BitMatrix matrix = new MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, width, height);
        try (ByteArrayOutputStream qrOut = new ByteArrayOutputStream()) {
            MatrixToImageWriter.writeToStream(matrix, "PNG", qrOut);
            return qrOut.toByteArray();
        }
    }
}
