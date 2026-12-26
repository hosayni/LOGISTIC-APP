package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "delivery_proofs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeliveryProof {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "assignment_id", nullable = false)
    private Long assignmentId;

    @Column(name = "shipment_id", nullable = false)
    private Long shipmentId;

    @Column(name = "driver_id", nullable = false)
    private Long driverId;

    @Enumerated(EnumType.STRING)
    @Column(name = "proof_type", nullable = false, length = 30)
    @Builder.Default
    private ProofType proofType = ProofType.PHOTO;

    @Column(name = "recipient_name", length = 150)
    private String recipientName;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    @Column(name = "storage_path", nullable = false, length = 500)
    private String storagePath;

    @Column(name = "storage_key", length = 255)
    private String storageKey;

    @Column(name = "captured_lat")
    private Double capturedLat;

    @Column(name = "captured_lng")
    private Double capturedLng;

    @Column(name = "captured_at", nullable = false, updatable = false)
    private Instant capturedAt;

    @PrePersist
    void onCreate() {
        if (this.capturedAt == null) {
            this.capturedAt = Instant.now();
        }
        if (this.proofType == null) {
            this.proofType = ProofType.PHOTO;
        }
    }
}
