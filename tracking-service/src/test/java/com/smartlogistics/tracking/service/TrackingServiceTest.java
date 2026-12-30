package com.smartlogistics.tracking.service;

import com.smartlogistics.tracking.dto.TrackingEventRequest;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrackingServiceTest {

    @Mock
    private TrackingEventRepository eventRepository;

    @Mock
    private ShipmentTrackingSummaryRepository summaryRepository;

    @Mock
    private DelayAlertRepository delayRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TrackingService trackingService;

    @Test
    void shouldCreateTrackingEvent() {

        TrackingEventRequest request = new TrackingEventRequest();

        request.setShipmentId(1L);
        request.setTrackingCode("SL-TEST-001");
        request.setStatus(TrackingStatus.CREATED);
        request.setLocation("Tanger");

        when(summaryRepository.findById(1L))
                .thenReturn(Optional.empty());

        when(summaryRepository.findByTrackingCode("SL-TEST-001"))
                .thenReturn(Optional.empty());

        when(eventRepository.save(any(TrackingEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TrackingEvent result = trackingService.createEvent(request);

        assertNotNull(result);
        assertEquals("SL-TEST-001", result.getTrackingCode());
        assertEquals(TrackingStatus.CREATED, result.getStatus());
        assertEquals("Tanger", result.getLocation());
        assertNotNull(result.getTimestamp());

        verify(summaryRepository).save(any(ShipmentTrackingSummary.class));
        verify(eventPublisher).publishEvent(result);
    }

    @Test
    void shouldReturnTrackingHistory() {

        TrackingEvent event = TrackingEvent.builder()
                .shipmentId(1L)
                .trackingCode("SL-TEST-001")
                .status(TrackingStatus.CREATED)
                .location("Tanger")
                .build();

        when(eventRepository.findByShipmentIdOrderByTimestampAsc(1L))
                .thenReturn(List.of(event));

        List<TrackingEvent> result = trackingService.getHistory(1L);

        assertEquals(1, result.size());
        assertEquals("Tanger", result.get(0).getLocation());
    }

    @Test
    void shouldRejectUnknownShipment() {

        when(summaryRepository.findById(999L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> trackingService.getSummary(999L)
        );

        assertEquals(404, exception.getStatusCode().value());
    }

    @Test
    void shouldResolveAlertWhenDelivered() {

        ShipmentTrackingSummary summary =
                new ShipmentTrackingSummary();

        summary.setShipmentId(1L);
        summary.setTrackingCode("SL-TEST-001");
        summary.setCurrentStatus(TrackingStatus.IN_TRANSIT);
        summary.setDelayed(true);

        DelayAlert alert = DelayAlert.builder()
                .shipmentId(1L)
                .status(TrackingStatus.IN_TRANSIT)
                .resolved(false)
                .build();

        TrackingEventRequest request = new TrackingEventRequest();

        request.setShipmentId(1L);
        request.setTrackingCode("SL-TEST-001");
        request.setStatus(TrackingStatus.DELIVERED);
        request.setLocation("Tetouan");

        when(summaryRepository.findById(1L))
                .thenReturn(Optional.of(summary));

        when(summaryRepository.findByTrackingCode("SL-TEST-001"))
                .thenReturn(Optional.of(summary));

        when(eventRepository.save(any(TrackingEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(delayRepository.findByShipmentIdOrderByDetectedAtDesc(1L))
                .thenReturn(List.of(alert));

        trackingService.createEvent(request);

        assertFalse(summary.isDelayed());
        assertTrue(alert.isResolved());
        assertEquals(TrackingStatus.DELIVERED, summary.getCurrentStatus());

        verify(delayRepository).saveAll(anyList());
    }

    @Test
    void equalTimestampDoesNotReplaceCurrentStatus() {
        java.time.Instant watermark = java.time.Instant.parse("2026-12-26T12:00:00.123456Z");
        ShipmentTrackingSummary summary = ShipmentTrackingSummary.builder()
                .shipmentId(1L).trackingCode("SL-TEST-001")
                .currentStatus(TrackingStatus.IN_TRANSIT).lastUpdate(watermark).build();
        TrackingEventRequest request = TrackingEventRequest.builder()
                .shipmentId(1L).trackingCode("SL-TEST-001")
                .status(TrackingStatus.CREATED).location("Tanger")
                .timestamp(watermark.plusNanos(999)).build();

        when(summaryRepository.findById(1L)).thenReturn(Optional.of(summary));
        when(summaryRepository.findByTrackingCode("SL-TEST-001")).thenReturn(Optional.of(summary));
        when(eventRepository.save(any(TrackingEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TrackingEvent event = trackingService.createEvent(request);
        assertEquals(watermark, event.getTimestamp());
        assertEquals(TrackingStatus.IN_TRANSIT, summary.getCurrentStatus());
        verify(summaryRepository, never()).save(any());
    }

    @Test
    void shouldReturnOnlyExistingSummariesInBatch() {
        ShipmentTrackingSummary existing = ShipmentTrackingSummary.builder()
                .shipmentId(1L)
                .trackingCode("SL-TEST-001")
                .currentStatus(TrackingStatus.IN_TRANSIT)
                .build();
        when(summaryRepository.findAllById(List.of(1L, 3L, 7L)))
                .thenReturn(List.of(existing));

        List<ShipmentTrackingSummary> result = trackingService.getSummaries(List.of(1L, 3L, 7L));

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getShipmentId());
        assertTrue(trackingService.getSummaries(List.of()).isEmpty());
    }

}
