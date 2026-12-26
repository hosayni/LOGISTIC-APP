package com.smartlogistics.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "shipment_tracking_summaries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipmentTrackingSummary {

    @Id
    private Long shipmentId;

    @Column(nullable = false, unique = true)
    private String trackingCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TrackingStatus currentStatus;

    private String lastLocation;
    private Instant lastUpdate;
    private Instant estimatedDelivery;
    private boolean delayed;
    private Double latitude;
    private Double longitude;
    private Long vehicleId;
    private Double speedKmh;
    private Instant positionRecordedAt;
    private Instant estimatedArrival;
    private Instant etaUpdatedAt;
    private String etaSource;
    private String lastGeofence;
    private Boolean geofenceInside;
}
