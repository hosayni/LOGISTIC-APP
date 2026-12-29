package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "delivery_attempts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeliveryAttempt {

    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "assignment_id", nullable = false)
    private Long assignmentId;

    @Column(name = "shipment_id", nullable = false)
    private Long shipmentId;

    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    @Column(name = "max_attempts", nullable = false)
    @Builder.Default
    private Integer maxAttempts = DEFAULT_MAX_ATTEMPTS;

    @Column(nullable = false, length = 20)
    private String outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_reason", length = 40)
    private FailureReason failureReason;

    @Column(name = "failure_notes", length = 500)
    private String failureNotes;

    @Column(name = "evidence_photo_key", length = 255)
    private String evidencePhotoKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "next_action", length = 40)
    private NextAction nextAction;

    @Column(name = "rescheduled_date")
    private LocalDate rescheduledDate;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    public NextAction actionForDisplay() {
        if (nextAction != null) return nextAction;
        if (failureReason == FailureReason.INVALID_ADDRESS) return NextAction.ADDRESS_REVIEW;
        if (failureReason == FailureReason.DAMAGED) return NextAction.DAMAGE_REVIEW;
        return null;
    }

    @PrePersist
    void onCreate() {
        if (this.occurredAt == null) {
            this.occurredAt = Instant.now();
        }
        if (this.maxAttempts == null) {
            this.maxAttempts = DEFAULT_MAX_ATTEMPTS;
        }
    }
}
