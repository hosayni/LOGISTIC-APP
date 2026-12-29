package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.smartlogistics.tracking.dto.TrackingEventRequest;
import com.smartlogistics.tracking.entity.ShipmentTrackingSummary;
import com.smartlogistics.tracking.entity.TrackingStatus;
import com.smartlogistics.tracking.repository.ShipmentTrackingSummaryRepository;
import com.smartlogistics.tracking.repository.TrackingEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Arrays;
import java.util.Comparator;

@Service
public class ShipmentIntegrationService {
    private final TrackingService tracking;
    private final ShipmentTrackingSummaryRepository summaries;
    private final TrackingEventRepository events;
    private final RestClient shipments;
    private final boolean enabled;

    public ShipmentIntegrationService(TrackingService tracking, ShipmentTrackingSummaryRepository summaries,
                                      TrackingEventRepository events,
                                      @Value("${tracking.shipment.sync.enabled:false}") boolean enabled,
                                      @Value("${tracking.shipment.url:http://localhost:8082}") String shipmentUrl) {
        this.tracking = tracking;
        this.summaries = summaries;
        this.events = events;
        this.enabled = enabled;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        this.shipments = RestClient.builder().baseUrl(shipmentUrl).requestFactory(factory).build();
    }

    // Imports existing shipments on lookup and reconciles a status missed before the queue was created.
    public synchronized void reconcile(String trackingCode) {
        if (!enabled) return;
        ShipmentSnapshot shipment;
        try {
            shipment = shipments.get().uri("/api/shipments/tracking/{code}", trackingCode)
                    .retrieve().body(ShipmentSnapshot.class);
        } catch (RestClientException ex) {
            return;
        }
        if (shipment == null || shipment.id() == null || shipment.status() == null
                || !trackingCode.equals(shipment.trackingCode())) return;
        ShipmentTrackingSummary existing = summaries.findById(shipment.id()).orElse(null);
        Instant eta = deliveryTime(shipment);
        if (existing != null && existing.getCurrentStatus() == shipment.status()
                && Objects.equals(existing.getEstimatedDelivery(), eta)) return;
        // Reuse recorded notifications to recover the actual history for shipments created before deployment.
        if (shipment.clientId() != null) {
            try {
                NotificationSnapshot[] history = shipments.get()
                        .uri(builder -> builder.path("/api/shipments/notifications")
                                .queryParam("clientId", shipment.clientId()).build())
                        .retrieve().body(NotificationSnapshot[].class);
                if (history != null) {
                    Arrays.stream(history)
                            .filter(n -> shipment.id().equals(n.shipmentId()) && trackingCode.equals(n.trackingCode())
                                    && n.status() != null && n.createdAt() != null)
                            .sorted(Comparator.comparing(NotificationSnapshot::createdAt))
                            .forEach(n -> {
                                Instant time = n.createdAt().toInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
                                if (!events.existsByShipmentIdAndStatusAndTimestamp(shipment.id(), n.status(), time)) {
                                    persist(shipment.id(), trackingCode, n.status(), time, eta, "Notification expédition");
                                }
                            });
                }
            } catch (RestClientException ex) {
                // A verified current snapshot is still available when historical notifications cannot be read.
            }
            existing = summaries.findById(shipment.id()).orElse(null);
            if (existing != null && existing.getCurrentStatus() == shipment.status()
                    && Objects.equals(existing.getEstimatedDelivery(), eta)) return;
        }
        Instant timestamp = existing == null && shipment.status() == TrackingStatus.CREATED
                && shipment.createdAt() != null ? shipment.createdAt().toInstant(ZoneOffset.UTC) : Instant.now();
        persist(shipment.id(), trackingCode, shipment.status(), timestamp, eta, "Synchronisation expédition");
    }

    public synchronized void receive(ShipmentNotification notification) {
        if (notification.shipmentId() == null || notification.trackingCode() == null
                || notification.newStatus() == null || notification.timestamp() == null) return;
        Instant timestamp = notification.timestamp().toInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        if (events.existsByShipmentIdAndStatusAndTimestamp(notification.shipmentId(),
                notification.newStatus(), timestamp)) return;
        Instant eta = null;
        try {
            var shipment = shipments.get().uri("/api/shipments/{id}", notification.shipmentId())
                    .retrieve().body(ShipmentSnapshot.class);
            if (shipment != null && notification.trackingCode().equals(shipment.trackingCode())) {
                eta = deliveryTime(shipment);
            }
        } catch (RestClientException ex) {
            // The notification remains useful if shipment-service is between transactions.
        }
        persist(notification.shipmentId(), notification.trackingCode(), notification.newStatus(),
                timestamp, eta, "Événement expédition");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public java.util.Optional<Long> findOwnerClientId(Long shipmentId) {
        if (!enabled || shipmentId == null) {
            return java.util.Optional.empty();
        }
        try {
            ShipmentSnapshot shipment = shipments.get().uri("/api/shipments/{id}", shipmentId)
                    .retrieve().body(ShipmentSnapshot.class);
            return shipment != null ? java.util.Optional.ofNullable(shipment.clientId()) : java.util.Optional.empty();
        } catch (RestClientException ex) {
            return java.util.Optional.empty();
        }
    }

    private Instant deliveryTime(ShipmentSnapshot shipment) {
        return shipment.estimatedDelivery() == null ? null
                : shipment.estimatedDelivery().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusSeconds(1);
    }

    private void persist(Long id, String code, TrackingStatus status, Instant timestamp, Instant eta, String comment) {
        tracking.createEvent(TrackingEventRequest.builder()
                .shipmentId(id).trackingCode(code).status(status).timestamp(timestamp.truncatedTo(ChronoUnit.MICROS))
                .estimatedDelivery(eta).location("Suivi logistique").comment(comment).build());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentSnapshot(Long id, String trackingCode, Long clientId, TrackingStatus status,
                                   LocalDate estimatedDelivery, LocalDateTime createdAt) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NotificationSnapshot(Long shipmentId, String trackingCode, TrackingStatus status, LocalDateTime createdAt) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentNotification(Long shipmentId, String trackingCode,
                                       TrackingStatus newStatus, LocalDateTime timestamp) {}
}
