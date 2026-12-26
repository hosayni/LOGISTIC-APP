package com.smartlogistics.tracking.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PublicTrackingToken {
    @Id
    @Column(length = 64)
    private String tokenHash;
    @Column(nullable = false)
    private Long shipmentId;
}
