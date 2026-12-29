package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.*;
import com.smartlogistics.billing.repository.*;
import io.minio.*;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.*;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceIssuanceService {
    private static final String BUCKET = "invoices";
    private final InvoiceRepository invoices;
    private final InvoiceSequenceRepository sequences;
    private final InvoiceLineItemRepository lines;
    private final InvoicePdfService pdfService;
    private final MinioClient minio;
    private final String sellerIce, sellerIf, sellerRc;

    public InvoiceIssuanceService(InvoiceRepository invoices, InvoiceSequenceRepository sequences,
            InvoiceLineItemRepository lines, InvoicePdfService pdfService, MinioClient minio,
            @Value("${billing.seller.ice:}") String sellerIce,
            @Value("${billing.seller.if:}") String sellerIf,
            @Value("${billing.seller.rc:}") String sellerRc) {
        this.invoices=invoices; this.sequences=sequences; this.lines=lines; this.pdfService=pdfService;
        this.minio=minio; this.sellerIce=sellerIce; this.sellerIf=sellerIf; this.sellerRc=sellerRc;
    }

    @Transactional
    public Invoice issue(Long id) {
        Invoice invoice = invoices.findForUpdate(id).orElseThrow(() -> new NoSuchElementException("Invoice not found"));
        if (invoice.status != Invoice.Status.PENDING) throw new IllegalStateException("Only pending invoices can be issued");
        prepareSeller(invoice);
        invoice.issuedAt = LocalDateTime.now(); invoice.dueDate = invoice.issuedAt.toLocalDate().plusDays(60);
        assignNumber(invoice);
        List<InvoiceLineItem> invoiceLines = new ArrayList<>(lines.findByInvoiceIdOrderById(invoice.id));
        if (invoiceLines.isEmpty() && invoice.amount.signum() != 0) {
            InvoiceLineItem fallback = new InvoiceLineItem(); fallback.lineType=InvoiceLineItem.LineType.BASE_FREIGHT;
            fallback.description="Transport"; fallback.unitPrice=invoice.amount; fallback.quantity=BigDecimal.ONE;
            fallback.lineTotalHt=invoice.amount; fallback.vatRate=new BigDecimal("0.20"); invoiceLines.add(fallback);
        }
        calculateTotals(invoice, invoiceLines);
        invoice.pdfReference = InvoicePdfService.resolvePdfReference(invoice);
        byte[] pdf = pdfService.generate(invoice, invoiceLines);
        invoice.pdfSha256Hash = sha256(pdf);
        invoice.pdfStorageKey = invoice.invoiceNumber + ".pdf";
        archive(invoice.pdfStorageKey, pdf);
        invoice.status = Invoice.Status.ISSUED;
        return invoices.save(invoice);
    }

    @Transactional
    public Invoice createCreditNote(Long originalId) {
        Invoice original = invoices.findForUpdate(originalId).orElseThrow(() -> new NoSuchElementException("Invoice not found"));
        if (original.status != Invoice.Status.ISSUED && original.status != Invoice.Status.PAID)
            throw new IllegalStateException("A credit note requires an issued invoice");
        Invoice credit = new Invoice();
        credit.documentType=Invoice.DocumentType.CREDIT_NOTE; credit.originalInvoiceId=original.id;
        credit.shipmentId=original.shipmentId; credit.clientId=original.clientId; credit.currency=original.currency;
        credit.clientIce=original.clientIce; credit.sellerIce=original.sellerIce; credit.sellerIf=original.sellerIf; credit.sellerRc=original.sellerRc;
        credit.issuedAt=LocalDateTime.now(); credit.dueDate=credit.issuedAt.toLocalDate().plusDays(60);
        assignNumber(credit);
        List<InvoiceLineItem> originalLines = lines.findByInvoiceIdOrderById(original.id);
        List<InvoiceLineItem> creditLines = new ArrayList<>();
        for (InvoiceLineItem source : originalLines) {
            InvoiceLineItem line = new InvoiceLineItem(); line.lineType=source.lineType; line.description=source.description;
            line.unitPrice=source.unitPrice.negate(); line.quantity=source.quantity; line.lineTotalHt=source.lineTotalHt.negate(); line.vatRate=source.vatRate;
            creditLines.add(line);
        }
        if (creditLines.isEmpty()) {
            InvoiceLineItem line=new InvoiceLineItem(); line.lineType=InvoiceLineItem.LineType.BASE_FREIGHT; line.description="Avoir facture " + original.invoiceNumber;
            line.unitPrice=original.totalHt.negate(); line.quantity=BigDecimal.ONE; line.lineTotalHt=original.totalHt.negate(); line.vatRate=new BigDecimal("0.20");
            creditLines.add(line);
        }
        calculateTotals(credit, creditLines);
        credit.pdfReference = InvoicePdfService.resolvePdfReference(credit);
        credit = invoices.save(credit);
        for (InvoiceLineItem line : creditLines) { line.invoiceId=credit.id; lines.save(line); }
        byte[] pdf=pdfService.generate(credit, creditLines);
        credit.pdfSha256Hash=sha256(pdf); credit.pdfStorageKey=credit.invoiceNumber + ".pdf"; archive(credit.pdfStorageKey, pdf);
        credit.status=Invoice.Status.ISSUED;
        return invoices.save(credit);
    }

    public byte[] download(Long id) {
        return downloadWithReference(id).content();
    }

    public DownloadedInvoicePdf downloadWithReference(Long id) {
        Invoice invoice = invoices.findById(id).orElseThrow(() -> new NoSuchElementException("Invoice not found"));
        if (invoice.pdfStorageKey == null) throw new IllegalStateException("Invoice has not been issued");
        String pdfReference = InvoicePdfService.resolvePdfReference(invoice);
        try (var object = minio.getObject(GetObjectArgs.builder().bucket(BUCKET).object(invoice.pdfStorageKey).build())) {
            return new DownloadedInvoicePdf(pdfReference, object.readAllBytes());
        } catch (Exception e) { throw new IllegalStateException("Unable to download invoice PDF", e); }
    }

    public record DownloadedInvoicePdf(String pdfReference, byte[] content) {}

    private void assignNumber(Invoice invoice) {
        int year=invoice.issuedAt.getYear(); String prefix=invoice.documentType == Invoice.DocumentType.CREDIT_NOTE ? "AVO" : "FAC";
        sequences.createIfMissing(year, prefix);
        InvoiceSequence sequence=sequences.findForUpdate(year, prefix).orElseThrow(() -> new IllegalStateException("Invoice sequence unavailable"));
        long next=++sequence.lastNumber;
        invoice.invoiceNumber=String.format(Locale.ROOT, "%s-%d-%06d", prefix, year, next);
        sequences.save(sequence);
    }

    private void calculateTotals(Invoice invoice, List<InvoiceLineItem> invoiceLines) {
        BigDecimal ht20=BigDecimal.ZERO, ht10=BigDecimal.ZERO;
        for (InvoiceLineItem line : invoiceLines) {
            BigDecimal ht=line.lineTotalHt.setScale(2, RoundingMode.HALF_UP);
            if (line.vatRate.compareTo(new BigDecimal("0.20")) == 0) ht20=ht20.add(ht);
            else if (line.vatRate.compareTo(new BigDecimal("0.10")) == 0) ht10=ht10.add(ht);
            else throw new IllegalArgumentException("Only VAT rates 20% and 10% are supported");
        }
        if (invoiceLines.isEmpty() && invoice.totalHt.signum() == 0 && invoice.amount.signum() != 0) {
            ht20=invoice.amount.setScale(2, RoundingMode.HALF_UP);
        }
        invoice.totalHt=ht20.add(ht10).setScale(2, RoundingMode.HALF_UP);
        invoice.vatAmount20=ht20.multiply(new BigDecimal("0.20")).setScale(2, RoundingMode.HALF_UP);
        invoice.vatAmount10=ht10.multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP);
        invoice.vatAmount=invoice.vatAmount20.add(invoice.vatAmount10).setScale(2, RoundingMode.HALF_UP);
        invoice.totalTtc=invoice.totalHt.add(invoice.vatAmount).setScale(2, RoundingMode.HALF_UP);
        if (invoice.documentType == Invoice.DocumentType.CREDIT_NOTE && invoice.totalTtc.signum() > 0) {
            invoice.totalHt=invoice.totalHt.negate(); invoice.vatAmount20=invoice.vatAmount20.negate(); invoice.vatAmount10=invoice.vatAmount10.negate();
            invoice.vatAmount=invoice.vatAmount.negate(); invoice.totalTtc=invoice.totalTtc.negate();
        }
        invoice.amount=invoice.totalTtc;
    }

    private void prepareSeller(Invoice invoice) {
        if (invoice.sellerIce == null) invoice.sellerIce=sellerIce;
        if (invoice.sellerIf == null) invoice.sellerIf=sellerIf;
        if (invoice.sellerRc == null) invoice.sellerRc=sellerRc;
        if (invoice.sellerIce == null || !invoice.sellerIce.matches("\\d{15}")) throw new IllegalStateException("Seller ICE must contain 15 digits");
        if (invoice.sellerIf == null || invoice.sellerIf.isBlank() || invoice.sellerRc == null || invoice.sellerRc.isBlank())
            throw new IllegalStateException("Seller IF and RC are required to issue an invoice");
    }
    private void archive(String key, byte[] pdf) {
        try {
            boolean exists=minio.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build());
            if (!exists) minio.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            minio.putObject(PutObjectArgs.builder().bucket(BUCKET).object(key).contentType("application/pdf")
                    .stream(new ByteArrayInputStream(pdf), pdf.length, -1).build());
        } catch (Exception e) { throw new IllegalStateException("Unable to archive invoice PDF in MinIO", e); }
    }
    private static String sha256(byte[] value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value)); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
