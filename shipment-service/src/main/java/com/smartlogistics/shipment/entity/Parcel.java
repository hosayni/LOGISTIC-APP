package com.smartlogistics.shipment.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "parcels")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Parcel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String lastOperation;
    private String currentHub;
    private String anomaly;
    @Column(unique = true)
    private Long returnedFromParcelId;
    private Long rescueScanDriver;

    @Column(nullable = false)
    private Double weightKg;

    @Column(nullable = false)
    private Double volumeM3;

    @Column(nullable = false)
    private boolean fragile;

    @Column(precision = 10, scale = 2)
    private BigDecimal lengthCm;

    @Column(precision = 10, scale = 2)
    private BigDecimal widthCm;

    @Column(precision = 10, scale = 2)
    private BigDecimal heightCm;

    @Builder.Default
    @Column(name = "volumetric_divisor")
    private Integer volumetricDivisor = 5000;

    @Column(precision = 10, scale = 2)
    private BigDecimal volumetricWeightKg;

    @Column(precision = 10, scale = 2)
    private BigDecimal billableWeightKg;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shipment_id", nullable = false)
    private Shipment shipment;

    @PrePersist
    protected void onCreate() {
        if (this.volumetricDivisor == null) {
            this.volumetricDivisor = 5000;
        }
    }
}
