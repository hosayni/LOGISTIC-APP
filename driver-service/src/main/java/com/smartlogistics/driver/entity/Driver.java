package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "drivers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Driver {

    public static final int DEFAULT_MAX_DAILY_DRIVING_MINUTES = 540; // 9h

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 150)
    private String fullName;

    @Column(nullable = false, unique = true, length = 180)
    private String email;

    @Column(nullable = false, length = 40)
    private String phone;

    @Column(name = "license_number", nullable = false, unique = true, length = 60)
    private String licenseNumber;

    @Column(name = "license_category", nullable = false, length = 20)
    private String licenseCategory;

    @Column(name = "license_classes", length = 60)
    private String licenseClasses;

    @Column(name = "license_expiry_date")
    private LocalDate licenseExpiryDate;

    @Column(name = "max_daily_driving_minutes")
    @Builder.Default
    private Integer maxDailyDrivingMinutes = DEFAULT_MAX_DAILY_DRIVING_MINUTES;

    @Column(name = "used_driving_minutes_today")
    @Builder.Default
    private Integer usedDrivingMinutesToday = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private DriverStatus status = DriverStatus.AVAILABLE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public int getRemainingDrivingMinutes() {
        int max = maxDailyDrivingMinutes != null ? maxDailyDrivingMinutes : DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        int used = usedDrivingMinutesToday != null ? usedDrivingMinutesToday : 0;
        return Math.max(0, max - used);
    }

    public boolean isLicenseExpired() {
        return licenseExpiryDate != null && licenseExpiryDate.isBefore(LocalDate.now());
    }

    public boolean canDriveVehicleType(String vehicleType) {
        if (vehicleType == null || vehicleType.isBlank()) {
            return true;
        }
        String normalizedType = vehicleType.trim().toUpperCase();
        String classesRaw = (licenseClasses != null && !licenseClasses.isBlank()) ? licenseClasses : licenseCategory;
        if (classesRaw == null || classesRaw.isBlank()) {
            return true;
        }
        String[] tokens = classesRaw.toUpperCase().split("[,;\\s]+");
        for (String token : tokens) {
            if ("TRUCK".equals(normalizedType) && (token.equals("C") || token.equals("EC") || token.equals("CE"))) {
                return true;
            }
            if ("VAN".equals(normalizedType) && (token.equals("B") || token.equals("C") || token.equals("EC") || token.equals("CE") || token.equals("D"))) {
                return true;
            }
            if ("MOTORCYCLE".equals(normalizedType) && (token.equals("A") || token.equals("A1") || token.equals("A2") || token.equals("B") || token.equals("C") || token.equals("EC") || token.equals("CE"))) {
                return true;
            }
        }
        return !normalizedType.equals("TRUCK") && !normalizedType.equals("VAN") && !normalizedType.equals("MOTORCYCLE");
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = DriverStatus.AVAILABLE;
        }
        if (this.maxDailyDrivingMinutes == null) {
            this.maxDailyDrivingMinutes = DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        }
        if (this.usedDrivingMinutesToday == null) {
            this.usedDrivingMinutesToday = 0;
        }
        if ((this.licenseClasses == null || this.licenseClasses.isBlank()) && this.licenseCategory != null) {
            this.licenseClasses = this.licenseCategory.toUpperCase();
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
