package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "invoiceNumber"))
public class Invoice {
    public enum Status { PENDING, ISSUED, PAID, OVERDUE }
    public enum DocumentType { INVOICE, CREDIT_NOTE }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, unique = true) public String invoiceNumber;
    public Long shipmentId, clientId;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal amount = BigDecimal.ZERO;
    public String currency = "MAD";
    @Enumerated(EnumType.STRING) @Column(nullable = false) public Status status = Status.PENDING;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public DocumentType documentType = DocumentType.INVOICE;
    public Long originalInvoiceId;
    @Column(length = 15) public String sellerIce;
    public String sellerIf, sellerRc, clientIce;
    public String clientEmail;
    @Column(nullable = false) public boolean isDisputed;
    @Column(precision = 12, scale = 2) public BigDecimal totalHt = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2) public BigDecimal vatAmount = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2) public BigDecimal vatAmount20 = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2) public BigDecimal vatAmount10 = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2) public BigDecimal totalTtc = BigDecimal.ZERO;
    public LocalDate dueDate;
    public String pdfStorageKey, pdfSha256Hash, pdfReference;
    public LocalDateTime issuedAt = LocalDateTime.now(), paidAt;
    @Transient private Status loadedStatus;
    @Transient private boolean authorizedPaymentConfirmation;

    public Invoice() {}

    @PostLoad public void rememberLoadedStatus() { loadedStatus = status; }
    @PrePersist public void rememberInitialStatus() { loadedStatus = status; }
    @PreUpdate public void preventIssuedChanges() {
        boolean confirmedPayment = loadedStatus == Status.ISSUED && status == Status.PAID && authorizedPaymentConfirmation;
        if ((loadedStatus == Status.ISSUED || loadedStatus == Status.PAID) && !confirmedPayment)
            throw new IllegalStateException("Issued or paid invoices are immutable");
        authorizedPaymentConfirmation = false;
        loadedStatus = status;
    }
    @PreRemove public void preventIssuedRemoval() {
        if (loadedStatus == Status.ISSUED || loadedStatus == Status.PAID || status == Status.ISSUED || status == Status.PAID)
            throw new IllegalStateException("Issued or paid invoices cannot be deleted");
    }
    public void authorizePaymentConfirmation() { authorizedPaymentConfirmation = true; }
}
