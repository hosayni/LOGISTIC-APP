package com.smartlogistics.tracking.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class GeofenceZone {
    public enum Kind { WAREHOUSE, DESTINATION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotBlank
    private String name;
    @NotNull
    @Enumerated(EnumType.STRING)
    private Kind kind;
    @Positive
    private Long shipmentId;
    @NotNull @DecimalMin("-90") @DecimalMax("90")
    private Double latitude;
    @NotNull @DecimalMin("-180") @DecimalMax("180")
    private Double longitude;
    @NotNull @DecimalMin("10") @DecimalMax("100000")
    private Double radiusMeters;
}
