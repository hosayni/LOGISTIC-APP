package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.dto.TelemetryRequest;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.PublicTrackingTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrackingV2Test {
    @Test
    void masksDeliveredPositionAndRejectsExpiredToken() {
        var repository = mock(PublicTrackingTokenRepository.class);
        var tracking = mock(TrackingService.class);
        var service = new PublicTrackingService(repository, tracking);
        var summary = ShipmentTrackingSummary.builder().shipmentId(1L)
                .currentStatus(TrackingStatus.DELIVERED).latitude(33.5).longitude(-7.6).build();
        when(repository.findById(anyString())).thenReturn(Optional.of(new PublicTrackingToken("hash", 1L)));
        when(tracking.getSummary(1L)).thenReturn(summary);
        var event = TrackingEvent.builder().status(TrackingStatus.DELIVERED)
                .timestamp(Instant.now().minusSeconds(86400)).location("private address").build();
        when(tracking.getHistory(1L)).thenReturn(List.of(event));
        String token = "a".repeat(43);
        var view = service.view(token);
        assertNull(view.latitude());
        assertNull(view.longitude());
        assertEquals(TrackingStatus.DELIVERED, view.events().get(0).status());
        event.setTimestamp(Instant.now().minusSeconds(15 * 86400));
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.view(token)).getStatusCode().value());
    }

    @Test
    void rejectsUnknownToken() {
        var service = new PublicTrackingService(mock(PublicTrackingTokenRepository.class), mock(TrackingService.class));
        assertThrows(ResponseStatusException.class, () -> service.view("a".repeat(43)));
    }

    @Test
    void hysteresisRequiresTwoConsecutivePositionsInEachDirection() {
        var state = new GeofenceState();
        assertFalse(state.observe(true));
        assertFalse(state.observe(false));
        assertFalse(state.observe(true));
        assertTrue(state.observe(true));
        assertTrue(state.isInside());
        assertFalse(state.observe(false));
        assertTrue(state.observe(false));
        assertFalse(state.isInside());
    }

    @Test
    void haversineFallbackUsesFortyKilometersPerHour() {
        assertEquals(111195, GeoDistance.meters(0, 0, 0, 1), 2);
        var service = new DynamicEtaService(new ObjectMapper(), "");
        var destination = new GeofenceZone();
        destination.setLatitude(0.0);
        destination.setLongitude(1.0);
        var position = new TelemetryRequest(1L, 1L, 0.0, 0.0, 40.0, Instant.now());
        var result = service.estimate(position, destination);
        assertEquals("HAVERSINE", result.source());
        assertEquals(position.recordedAt().plusSeconds(10008), result.arrival());
    }

    @Test
    void telemetryPublishRejectsFarFutureTimestampWith400() {
        var summaries = mock(com.smartlogistics.tracking.repository.ShipmentTrackingSummaryRepository.class);
        var service = new TelemetryService(
                mock(org.springframework.kafka.core.KafkaTemplate.class),
                new ObjectMapper(),
                summaries,
                mock(jakarta.validation.Validator.class),
                mock(GeofenceService.class),
                mock(com.smartlogistics.tracking.repository.GpsPositionRepository.class),
                mock(org.springframework.transaction.support.TransactionTemplate.class)
        );
        var farFuture = new TelemetryRequest(1L, 1L, 33.5, -7.6, 50.0, Instant.now().plusSeconds(300));
        var ex = assertThrows(ResponseStatusException.class, () -> service.publish(farFuture));
        assertEquals(400, ex.getStatusCode().value());

        // Within 2-minute tolerance passes timestamp validation and proceeds to summary lookup
        when(summaries.findById(99L)).thenReturn(Optional.empty());
        var slightSkew = new TelemetryRequest(1L, 99L, 33.5, -7.6, 50.0, Instant.now().plusSeconds(30));
        var notFound = assertThrows(ResponseStatusException.class, () -> service.publish(slightSkew));
        assertEquals(404, notFound.getStatusCode().value());
    }
}
