package com.smartlogistics.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "tracking_gps_positions", indexes = @Index(columnList = "shipmentId,recordedAt"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GpsPosition {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long shipmentId;
    @Column(nullable = false) private Long vehicleId;
    @Column(nullable = false) private Double latitude;
    @Column(nullable = false) private Double longitude;
    @Column(nullable = false) private Double speedKmh;
    @Column(nullable = false) private Instant recordedAt;
}
