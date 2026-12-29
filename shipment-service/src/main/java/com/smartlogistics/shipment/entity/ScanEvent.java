package com.smartlogistics.shipment.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Getter @Setter @NoArgsConstructor
public class ScanEvent {
    @Id private UUID eventId;
    private Long parcelId;
    private Long shipmentId;
    private Long routePlanId;
    private String operation;
    private String hub;
    private Long operatorId;
    private Instant scannedAt;
}
