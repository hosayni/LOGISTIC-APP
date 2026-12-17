package com.smartlogistics.tracking.streams;

import com.smartlogistics.tracking.entity.ShipmentTrackingSummary;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
public class TrackingStreamState extends ShipmentTrackingSummary {

    private Instant stageStartedAt;

    private Set<String> alertedStatuses = new HashSet<>();
}
