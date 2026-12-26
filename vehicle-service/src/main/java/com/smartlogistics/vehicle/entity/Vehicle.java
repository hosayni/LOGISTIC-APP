package com.smartlogistics.vehicle.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "vehicles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "license_plate", nullable = false, unique = true, length = 40)
    private String licensePlate;

    @Column(name = "vin", unique = true, length = 32)
    private String vin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VehicleType type;

    @Column(name = "max_weight_kg", nullable = false)
    private Double maxWeightKg;

    @Column(name = "max_volume_m3", nullable = false)
    private Double maxVolumeM3;

    @Column(name = "current_odometer_km")
    @Builder.Default
    private Double currentOdometerKm = 0.0;

    @Column(name = "max_payload_kg")
    private Double maxPayloadKg;

    @Column(name = "cargo_volume_m3")
    private Double cargoVolumeM3;

    @Column(name = "height_meters")
    private Double heightMeters;

    @Enumerated(EnumType.STRING)
    @Column(name = "required_license_class", length = 10)
    private LicenseClass requiredLicenseClass;

    @Column(name = "capabilities", length = 255)
    private String capabilities;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private VehicleStatus status = VehicleStatus.AVAILABLE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "vehicle", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<MaintenanceLog> maintenanceLogs = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = VehicleStatus.AVAILABLE;
        }
        if (this.currentOdometerKm == null) {
            this.currentOdometerKm = 0.0;
        }
        if (this.maxPayloadKg == null) {
            this.maxPayloadKg = this.maxWeightKg;
        }
        if (this.cargoVolumeM3 == null) {
            this.cargoVolumeM3 = this.maxVolumeM3;
        }
    }
}
