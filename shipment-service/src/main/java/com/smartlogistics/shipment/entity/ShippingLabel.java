package com.smartlogistics.shipment.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "shipping_labels", indexes = {
        @Index(name = "idx_shipping_label_shipment", columnList = "shipmentId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShippingLabel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long shipmentId;

    @Column(nullable = false, length = 32)
    private String trackingCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LabelFormat format;

    @Column(nullable = false, length = 255)
    private String storageKey;

    @Column(length = 64)
    private String pdfReference;

    @Builder.Default
    @Column(nullable = false)
    private int reprintCount = 0;

    @Column(nullable = false)
    private LocalDateTime generatedAt;

    @PrePersist
    protected void onCreate() {
        if (this.generatedAt == null) {
            this.generatedAt = LocalDateTime.now();
        }
    }
}
