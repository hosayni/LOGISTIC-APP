package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "route_plans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoutePlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long driverId;
    private Long vehicleId;
    private String originHub;
    private String destinationHub;
    private Long vehicleAwaitingMaintenance;
    private Boolean manifestPending;
    private Long rescuePreviousUser;

    @Column(name = "plan_date", nullable = false)
    private LocalDate planDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private RoutePlanStatus status = RoutePlanStatus.PENDING;

    @Column(name = "total_distance_km")
    private Double totalDistanceKm;

    @Column(name = "total_duration_minutes")
    private Integer totalDurationMinutes;

    @Column(name = "distance_source", length = 20)
    private String distanceSource;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.planDate == null) {
            this.planDate = LocalDate.now();
        }
        if (this.status == null) {
            this.status = RoutePlanStatus.PENDING;
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
