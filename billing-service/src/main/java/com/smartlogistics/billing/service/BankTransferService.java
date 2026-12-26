package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.*;
import com.smartlogistics.billing.repository.*;
import io.minio.*;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BankTransferService {
    private static final String BUCKET="invoices";
    private final InvoiceRepository invoices;
    private final BankTransferProofRepository proofs;
    private final MinioClient minio;
    public BankTransferService(InvoiceRepository invoices, BankTransferProofRepository proofs, MinioClient minio) {
        this.invoices=invoices; this.proofs=proofs; this.minio=minio;
    }

    @Transactional
    public BankTransferProof uploadProof(Long invoiceId, String contentType, byte[] content) {
        Invoice invoice=invoices.findById(invoiceId).orElseThrow(() -> new java.util.NoSuchElementException("Invoice not found"));
        if (invoice.status != Invoice.Status.ISSUED) throw new IllegalStateException("Proof can only be uploaded for an issued invoice");
        if (contentType == null || (!contentType.equals("application/pdf") && !contentType.startsWith("image/")))
            throw new IllegalArgumentException("Bank transfer proof must be a PDF or image");
        if (proofs.existsByInvoiceId(invoiceId)) throw new IllegalStateException("A bank transfer proof already exists");
        String key="bank-transfer-proofs/" + invoiceId + "/" + UUID.randomUUID();
        try {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build()))
                minio.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            minio.putObject(PutObjectArgs.builder().bucket(BUCKET).object(key).contentType(contentType)
                    .stream(new ByteArrayInputStream(content), content.length, -1).build());
        } catch (Exception e) { throw new IllegalStateException("Unable to archive bank transfer proof", e); }
        return proofs.save(new BankTransferProof(invoiceId, key, contentType));
    }

    @Transactional
    public Invoice confirmPayment(Long invoiceId) {
        Invoice invoice=invoices.findForUpdate(invoiceId).orElseThrow(() -> new java.util.NoSuchElementException("Invoice not found"));
        if (invoice.status != Invoice.Status.ISSUED) throw new IllegalStateException("Only an issued invoice can be paid");
        if (!proofs.existsByInvoiceId(invoiceId)) throw new IllegalStateException("Bank transfer proof is required");
        invoice.status=Invoice.Status.PAID; invoice.paidAt=LocalDateTime.now(); invoice.authorizePaymentConfirmation();
        return invoices.save(invoice);
    }
}
