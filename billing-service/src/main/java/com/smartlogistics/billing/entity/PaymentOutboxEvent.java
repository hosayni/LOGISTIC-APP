package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_outbox_events", indexes = {
        @Index(name = "idx_payment_outbox_status_next", columnList = "status,nextAttemptAt,createdAt")
})
public class PaymentOutboxEvent {

    public enum Status { PENDING, PUBLISHED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    public UUID id;

    @Column(nullable = false)
    public Long paymentId;

    @Column(nullable = false)
    public Long shipmentId;

    @Column(nullable = false, length = 64)
    public String routingKey;

    @Column(nullable = false, columnDefinition = "TEXT")
    public String payloadJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Status status = Status.PENDING;

    @Column(nullable = false)
    public int retryCount = 0;

    @Column(nullable = false, updatable = false)
    public Instant createdAt;

    public Instant nextAttemptAt;

    public Instant publishedAt;

    @Column(length = 500)
    public String lastError;

    public PaymentOutboxEvent() {}

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.nextAttemptAt == null) {
            this.nextAttemptAt = this.createdAt;
        }
        if (this.status == null) {
            this.status = Status.PENDING;
        }
    }
}
