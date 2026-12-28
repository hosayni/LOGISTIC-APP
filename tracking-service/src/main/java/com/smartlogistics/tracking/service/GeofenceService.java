package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.dto.TelemetryRequest;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class GeofenceService {
    private final GeofenceZoneRepository zones;
    private final GeofenceStateRepository states;
    private final ShipmentTrackingSummaryRepository summaries;
    private final DynamicEtaService eta;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;

    public void accept(TelemetryRequest position) throws Exception {
        var applicable = zones.findByShipmentIdOrShipmentIdIsNull(position.shipmentId());
        ShipmentTrackingSummary summary = summaries.findById(position.shipmentId()).orElseThrow();
        boolean destinationEntered = false;
        for (GeofenceZone zone : applicable) {
            String id = position.shipmentId() + ":" + zone.getId();
            GeofenceState state = states.findById(id).orElseGet(() -> {
                GeofenceState created = new GeofenceState();
                created.setId(id);
                return created;
            });
            boolean inside = GeoDistance.meters(position.lat(), position.lng(), zone.getLatitude(), zone.getLongitude()) <= zone.getRadiusMeters();
            if (state.observe(inside)) {
                destinationEntered |= state.isInside() && zone.getKind() == GeofenceZone.Kind.DESTINATION;
                String topic = state.isInside() ? "tracking.geofence.entered.v1" : "tracking.geofence.exited.v1";
                summary.setLastGeofence(zone.getName());
                summary.setGeofenceInside(state.isInside());
                publish(topic, position.shipmentId().toString(), Map.of(
                        "eventId", id + ":" + position.recordedAt(), "shipmentId", position.shipmentId(),
                        "vehicleId", position.vehicleId(), "zoneId", zone.getId(),
                        "kind", zone.getKind(), "recordedAt", position.recordedAt()));
            }
            states.save(state);
        }
        if (destinationEntered || summary.getEtaUpdatedAt() == null || !position.recordedAt().isBefore(summary.getEtaUpdatedAt().plusSeconds(30))) {
            var destination = applicable.stream().filter(zone -> zone.getKind() == GeofenceZone.Kind.DESTINATION)
                    .min(Comparator.comparing(GeofenceZone::getId));
            if (destination.isPresent()) {
                var estimate = eta.estimate(position, destination.get());
                summary.setEstimatedArrival(estimate.arrival());
                summary.setEtaSource(estimate.source());
                summary.setEtaUpdatedAt(position.recordedAt());
                publish("tracking.eta.updated.v1", position.shipmentId().toString(),
                        Map.of("shipmentId", position.shipmentId(), "estimatedArrival", estimate.arrival(),
                                "etaUpdatedAt", position.recordedAt()));
            }
        }
        summaries.save(summary);
    }

    private void publish(String topic, String key, Map<String, ?> event) throws Exception {
        kafka.send(topic, key, mapper.writeValueAsString(event)).get(10, TimeUnit.SECONDS);
    }
}
