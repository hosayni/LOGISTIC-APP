package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "assignments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long routePlanId;
    private Integer stopNumber;
    private String originHub;
    private String destinationHub;

    @Column(name = "driver_id", nullable = false)
    private Long driverId;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Column(name = "shipment_id", nullable = false)
    private Long shipmentId;

    @Column(name = "idempotency_key", unique = true, length = 120)
    private String idempotencyKey;

    @Version
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private AssignmentStatus status = AssignmentStatus.ACTIVE;

    @Column(length = 500)
    private String notes;

    @Column(name = "attempt_count", nullable = false)
    @Builder.Default
    private Integer attemptCount = 0;

    @Column(name = "otp_hash", length = 120)
    private String otpHash;

    @Column(name = "otp_attempts", nullable = false)
    @Builder.Default
    private Integer otpAttempts = 0;

    @Column(name = "otp_expires_at")
    private Instant otpExpiresAt;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    void onCreate() {
        if (this.assignedAt == null) {
            this.assignedAt = Instant.now();
        }
        if (this.status == null) {
            this.status = AssignmentStatus.ACTIVE;
        }
        if (this.attemptCount == null) {
            this.attemptCount = 0;
        }
        if (this.otpAttempts == null) {
            this.otpAttempts = 0;
        }
    }
}
