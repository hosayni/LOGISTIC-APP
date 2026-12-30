package com.smartlogistics.tracking.service;

import com.smartlogistics.tracking.dto.TrackingEventRequest;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TrackingService {

    private final TrackingEventRepository eventRepository;
    private final ShipmentTrackingSummaryRepository summaryRepository;
    private final DelayAlertRepository delayRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public TrackingEvent createEvent(TrackingEventRequest request) {

        Instant timestamp = (request.getTimestamp() == null
                ? Instant.now()
                : request.getTimestamp()).truncatedTo(ChronoUnit.MICROS);

        ShipmentTrackingSummary summary = summaryRepository
                .findById(request.getShipmentId())
                .orElseGet(ShipmentTrackingSummary::new);

        if (summary.getTrackingCode() != null
                && !summary.getTrackingCode().equals(request.getTrackingCode())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Tracking code mismatch");
        }

        summaryRepository.findByTrackingCode(request.getTrackingCode())
                .ifPresent(existing -> {
                    if (!existing.getShipmentId().equals(request.getShipmentId())) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT, "Tracking code already used");
                    }
                });

        TrackingEvent event = TrackingEvent.builder()
                .shipmentId(request.getShipmentId())
                .trackingCode(request.getTrackingCode())
                .status(request.getStatus())
                .location(request.getLocation())
                .comment(request.getComment())
                .timestamp(timestamp)
                .estimatedDelivery(request.getEstimatedDelivery() == null ? null : request.getEstimatedDelivery().truncatedTo(ChronoUnit.MICROS))
                .build();

        event = eventRepository.save(event);

        if (summary.getLastUpdate() == null
                || timestamp.isAfter(summary.getLastUpdate())) {

            summary.setShipmentId(event.getShipmentId());
            summary.setTrackingCode(event.getTrackingCode());
            summary.setCurrentStatus(event.getStatus());
            summary.setLastLocation(event.getLocation());
            summary.setLastUpdate(timestamp);

            if (event.getEstimatedDelivery() != null) {
                summary.setEstimatedDelivery(event.getEstimatedDelivery());
            }

            if (event.getStatus() == TrackingStatus.DELIVERED
                    || event.getStatus() == TrackingStatus.RETURNED
                    || event.getStatus() == TrackingStatus.CANCELLED
                    || event.getStatus() == TrackingStatus.LOST) {

                summary.setDelayed(false);

                List<DelayAlert> alerts = delayRepository
                        .findByShipmentIdOrderByDetectedAtDesc(
                                event.getShipmentId());

                for (DelayAlert alert : alerts) {
                    if (!alert.isResolved()) {
                        alert.setResolved(true);
                    }
                }

                delayRepository.saveAll(alerts);
            }

            summaryRepository.save(summary);
        }

        eventPublisher.publishEvent(event);
        return event;
    }

    @Transactional(readOnly = true)
    public List<TrackingEvent> getHistory(Long shipmentId) {
        return eventRepository
                .findByShipmentIdOrderByTimestampAsc(shipmentId);
    }

    @Transactional(readOnly = true)
    public List<TrackingEvent> getHistoryByCode(String trackingCode) {
        return eventRepository
                .findByTrackingCodeOrderByTimestampAsc(trackingCode);
    }

    @Transactional(readOnly = true)
    public ShipmentTrackingSummary getSummary(Long shipmentId) {
        return summaryRepository.findById(shipmentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Shipment not found"));
    }

    @Transactional(readOnly = true)
    public List<ShipmentTrackingSummary> getSummaries(List<Long> shipmentIds) {
        if (shipmentIds == null || shipmentIds.isEmpty()) {
            return List.of();
        }
        return summaryRepository.findAllById(shipmentIds);
    }

    @Transactional(readOnly = true)
    public ShipmentTrackingSummary getSummaryByCode(String trackingCode) {
        return summaryRepository.findByTrackingCode(trackingCode)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Tracking code not found"));
    }

    @Transactional(readOnly = true)
    public List<DelayAlert> getDelays() {
        return delayRepository
                .findByResolvedFalseOrderByDetectedAtDesc();
    }
}
