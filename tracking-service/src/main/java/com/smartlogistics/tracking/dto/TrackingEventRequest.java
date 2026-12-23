package com.smartlogistics.tracking.dto;

import com.smartlogistics.tracking.entity.TrackingStatus;
import jakarta.validation.constraints.*;
import java.time.Instant;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrackingEventRequest {

    @NotNull
    @Positive
    private Long shipmentId;

    @NotBlank
    private String trackingCode;

    @NotNull
    private TrackingStatus status;

    @NotBlank
    private String location;

    @Size(max = 1000)
    private String comment;

    private Instant timestamp;

    private Instant estimatedDelivery;
}
