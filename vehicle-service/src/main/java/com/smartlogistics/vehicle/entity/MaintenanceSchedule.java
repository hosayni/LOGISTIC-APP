package com.smartlogistics.vehicle.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "maintenance_schedules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Column(name = "task_type", nullable = false, length = 120)
    private String taskType;

    @Column(name = "distance_interval_km")
    private Double distanceIntervalKm;

    @Column(name = "date_interval_days")
    private Integer dateIntervalDays;

    @Column(name = "last_triggered_odometer_km")
    private Double lastTriggeredOdometerKm;

    @Column(name = "last_triggered_date")
    private LocalDate lastTriggeredDate;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.lastTriggeredDate == null) {
            this.lastTriggeredDate = LocalDate.now();
        }
    }
}
