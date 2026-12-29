package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "processed_webhook_events")
public class ProcessedWebhookEvent {
    @Id @Column(nullable = false, updatable = false) public String eventId;
    @Column(nullable = false, updatable = false) public LocalDateTime processedAt;
    public ProcessedWebhookEvent() {}
    public ProcessedWebhookEvent(String eventId) { this.eventId=eventId; this.processedAt=LocalDateTime.now(); }
    @PreUpdate public void immutableUpdate() { throw new IllegalStateException("Processed webhook events are immutable"); }
    @PreRemove public void immutableDelete() { throw new IllegalStateException("Processed webhook events cannot be deleted"); }
}
