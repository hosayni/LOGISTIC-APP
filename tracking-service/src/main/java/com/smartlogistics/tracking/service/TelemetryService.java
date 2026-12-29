package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.dto.TelemetryRequest;
import com.smartlogistics.tracking.repository.ShipmentTrackingSummaryRepository;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class TelemetryService {
    public static final String TOPIC = "tracking.vehicle.telemetry.v1";
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    private final ShipmentTrackingSummaryRepository summaries;
    private final Validator validator;
    private final GeofenceService geofences;
    private final com.smartlogistics.tracking.repository.GpsPositionRepository positions;
    private final TransactionTemplate transactionTemplate;

    public void publish(TelemetryRequest request) {
        if (request.recordedAt() != null
                && request.recordedAt().isAfter(java.time.Instant.now().plusSeconds(120))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "recordedAt cannot be more than 2 minutes in the future");
        }
        var summary = summaries.findById(request.shipmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found"));
        if (summary.getCurrentStatus() == com.smartlogistics.tracking.entity.TrackingStatus.DELIVERED
                || summary.getCurrentStatus() == com.smartlogistics.tracking.entity.TrackingStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tracking is closed for this shipment");
        }
        try {
            kafka.send(TOPIC, request.vehicleId().toString(), mapper.writeValueAsString(request))
                    .get(10, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telemetry publication interrupted");
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telemetry unavailable");
        }
    }

    @KafkaListener(topics = TOPIC, groupId = "tracking-telemetry-v1")
    public void consume(String json, @Header(KafkaHeaders.RECEIVED_KEY) String key) throws Exception {
        TelemetryRequest request = mapper.readValue(json, TelemetryRequest.class);
        if (!validator.validate(request).isEmpty() || !request.vehicleId().toString().equals(key)) {
            return;
        }
        TelemetryRequest normalized = new TelemetryRequest(request.vehicleId(), request.shipmentId(), request.lat(), request.lng(), request.speedKmh(), request.recordedAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        Boolean updated = transactionTemplate.execute(status -> {
            if (summaries.updatePosition(normalized.shipmentId(), normalized.vehicleId(), normalized.lat(), normalized.lng(),
                    normalized.speedKmh(), normalized.recordedAt()) > 0) {
                positions.save(com.smartlogistics.tracking.entity.GpsPosition.builder()
                        .shipmentId(normalized.shipmentId()).vehicleId(normalized.vehicleId())
                        .latitude(normalized.lat()).longitude(normalized.lng()).speedKmh(normalized.speedKmh())
                        .recordedAt(normalized.recordedAt()).build());
                return true;
            }
            return false;
        });
        if (Boolean.TRUE.equals(updated)) {
            geofences.accept(normalized);
        }
    }
}
