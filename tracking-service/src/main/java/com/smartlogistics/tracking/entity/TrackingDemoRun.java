package com.smartlogistics.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrackingDemoRun {
    @Id private Long shipmentId;
    @Column(nullable = false) private Long vehicleId;
    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false, columnDefinition = "text") private String routeJson;
}
