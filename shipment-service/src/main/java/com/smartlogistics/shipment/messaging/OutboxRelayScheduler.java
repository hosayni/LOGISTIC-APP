package com.smartlogistics.shipment.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.ShipmentNotificationEvent;
import com.smartlogistics.shipment.entity.OutboxEvent;
import com.smartlogistics.shipment.entity.OutboxStatus;
import com.smartlogistics.shipment.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelayScheduler {

    private static final int MAX_FAILURE_HOURS = 24;
    private static final long BASE_BACKOFF_SECONDS = 30;
    private static final long MAX_BACKOFF_SECONDS = 1800;

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 3000)
    @Transactional
    public void relayPendingEvents() {
        List<OutboxEvent> pendingEvents = outboxEventRepository.findDueEvents(
                OutboxStatus.PENDING, LocalDateTime.now(), PageRequest.of(0, 50));
        for (OutboxEvent event : pendingEvents) {
            publishSingleEvent(event);
        }
    }

    @Transactional
    public int replayFailedEvents() {
        List<OutboxEvent> failedEvents = outboxEventRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.FAILED);
        LocalDateTime now = LocalDateTime.now();
        for (OutboxEvent event : failedEvents) {
            event.setStatus(OutboxStatus.PENDING);
            event.setRetryCount(0);
            event.setNextAttemptAt(now);
            event.setLastError(null);
        }
        outboxEventRepository.saveAll(failedEvents);
        return failedEvents.size();
    }

    public void publishSingleEvent(OutboxEvent event) {
        try {
            ShipmentNotificationEvent payload = objectMapper.readValue(
                    event.getPayloadJson(), ShipmentNotificationEvent.class);

            CorrelationData correlationData = new CorrelationData(event.getId().toString());
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.EXCHANGE_NOTIFICATIONS,
                    event.getRoutingKey(),
                    payload,
                    correlationData
            );

            CorrelationData.Confirm confirm = correlationData.getFuture().get(5, TimeUnit.SECONDS);
            if (confirm != null && confirm.isAck()) {
                event.setStatus(OutboxStatus.PUBLISHED);
                event.setPublishedAt(LocalDateTime.now());
                event.setLastError(null);
                outboxEventRepository.save(event);
                log.debug("OutboxEvent {} publié avec Publisher Confirm ACK", event.getId());
            } else {
                markRetryOrFailed(event, confirm != null ? confirm.getReason() : "NACK sans raison");
            }
        } catch (Exception ex) {
            markRetryOrFailed(event, ex.getMessage());
        }
    }

    private void markRetryOrFailed(OutboxEvent event, String reason) {
        int nextRetry = event.getRetryCount() + 1;
        event.setRetryCount(nextRetry);
        event.setLastError(reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason);
        LocalDateTime now = LocalDateTime.now();
        if (event.getCreatedAt() != null && event.getCreatedAt().plusHours(MAX_FAILURE_HOURS).isBefore(now)) {
            event.setStatus(OutboxStatus.FAILED);
            log.error("OutboxEvent {} marqué FAILED après 24h ({} tentatives) : {}", event.getId(), nextRetry, reason);
        } else {
            long delaySeconds = Math.min(MAX_BACKOFF_SECONDS, BASE_BACKOFF_SECONDS * (1L << Math.min(nextRetry - 1, 6)));
            event.setNextAttemptAt(now.plusSeconds(delaySeconds));
            log.warn("Échec publication OutboxEvent {} (tentative {}, prochain essai dans {}s): {}",
                    event.getId(), nextRetry, delaySeconds, reason);
        }
        outboxEventRepository.save(event);
    }
}
