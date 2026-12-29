package com.smartlogistics.driver.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "driver_incidents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DriverIncident {
    public enum Type { MECHANICAL, FLAT_TIRE, ACCIDENT, NO_FUEL, DAMAGED_PARCEL, OTHER }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;
    private Long assignmentId;
    private Long routePlanId;
    private Long shipmentId;
    private Long driverId;
    private Long vehicleId;
    private Instant reportedAt;

    public DriverIncident(Assignment mission, Type type) {
        this.type = type;
        assignmentId = mission.getId();
        routePlanId = mission.getRoutePlanId();
        shipmentId = mission.getShipmentId();
        driverId = mission.getDriverId();
        vehicleId = mission.getVehicleId();
        reportedAt = Instant.now();
    }
}
