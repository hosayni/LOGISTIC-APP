package com.smartlogistics.shipment.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "shipment_status_history", indexes = {
        @Index(name = "idx_status_history_shipment", columnList = "shipmentId,occurredAt")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipmentStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long shipmentId;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, updatable = false)
    private ShipmentStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private ShipmentStatus newStatus;

    @Column(length = 64, updatable = false)
    private String reasonCode;

    @Column(length = 128, updatable = false)
    private String actorId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime recordedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.recordedAt == null) {
            this.recordedAt = now;
        }
        if (this.occurredAt == null) {
            this.occurredAt = now;
        }
    }
}
