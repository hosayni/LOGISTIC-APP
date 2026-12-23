package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.*;
import com.smartlogistics.tracking.streams.TrackingStreamState;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class DelayDetectionService {

    private final ShipmentTrackingSummaryRepository summaryRepository;
    private final DelayAlertRepository delayRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    @KafkaListener(
        topics = "tracking-delayed-summaries",
        groupId = "tracking-delay-consumer"
    )
    @Transactional
    public void consumeDelay(String message) throws Exception {

        TrackingStreamState state = objectMapper.readValue(
            message, TrackingStreamState.class
        );

        ShipmentTrackingSummary summary = summaryRepository
            .findById(state.getShipmentId())
            .orElseThrow();

        TrackingStatus status = state.getCurrentStatus();

        if (summary.getCurrentStatus() != status
                || status == TrackingStatus.DELIVERED
                || status == TrackingStatus.CANCELLED) {
            return;
        }

        Instant now = Instant.now();

        boolean etaExceeded =
            summary.getEstimatedDelivery() != null
            && now.isAfter(summary.getEstimatedDelivery());

        summary.setDelayed(true);
        summaryRepository.save(summary);

        if (delayRepository.existsByShipmentIdAndStatus(
                summary.getShipmentId(), status)) {
            log.info("Delay already registered: {}",
                summary.getShipmentId());
            return;
        }

        String reason = etaExceeded
            ? "Estimated delivery date exceeded"
            : "Maximum stage duration exceeded";

        DelayAlert alert = DelayAlert.builder()
            .shipmentId(summary.getShipmentId())
            .status(status)
            .reason(reason)
            .detectedAt(now)
            .resolved(false)
            .build();

        alert = delayRepository.save(alert);

        eventPublisher.publishEvent(alert);

        log.info("Kafka delay registered: {}",
            summary.getShipmentId());
    }
}
