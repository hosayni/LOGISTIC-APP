package com.smartlogistics.shipment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "processed_payment_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedPaymentEvent {

    @Id
    @Column(length = 128)
    private String eventKey;

    @Column(nullable = false)
    private Instant processedAt;
}
