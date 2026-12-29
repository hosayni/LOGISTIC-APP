package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments", indexes = {
        @Index(name = "idx_payments_shipment_id", columnList = "shipmentId"),
        @Index(name = "idx_payments_client_id", columnList = "clientId"),
        @Index(name = "idx_payments_public_token", columnList = "publicToken", unique = true)
})
public class Payment {

    public enum PayerType { SENDER, RECIPIENT }
    public enum Purpose { SHIPPING_FEE, COD, INVOICE }
    public enum Method { SIMULATED_ONLINE }
    public enum Status { PENDING, PAID, FAILED, EXPIRED, REFUNDED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long shipmentId;

    @Column(length = 64)
    public String trackingCode;

    public Long invoiceId;

    public Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public PayerType payerType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Purpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    public Method method = Method.SIMULATED_ONLINE;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(nullable = false, length = 8)
    public String currency = "MAD";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Status status = Status.PENDING;

    @Column(nullable = false, unique = true, length = 120)
    public String idempotencyKey;

    @Column(unique = true, length = 128)
    public String publicToken;

    public Instant expiresAt;

    public Instant paidAt;

    public Instant refundedAt;

    @Column(length = 120)
    public String providerReference;

    @Column(nullable = false, updatable = false)
    public Instant createdAt;

    @Column(nullable = false)
    public Instant updatedAt;

    public Payment() {}

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) this.createdAt = now;
        this.updatedAt = now;
        if (this.currency == null || this.currency.isBlank()) this.currency = "MAD";
        if (this.method == null) this.method = Method.SIMULATED_ONLINE;
        if (this.status == null) this.status = Status.PENDING;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
