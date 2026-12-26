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

    private static final int MAX_RETRIES = 5;

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 3000)
    @Transactional
    public void relayPendingEvents() {
        List<OutboxEvent> pendingEvents = outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        for (OutboxEvent event : pendingEvents) {
            publishSingleEvent(event);
        }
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
        if (nextRetry >= MAX_RETRIES) {
            event.setStatus(OutboxStatus.FAILED);
            log.error("OutboxEvent {} marqué FAILED après {} tentatives : {}", event.getId(), nextRetry, reason);
        } else {
            log.warn("Échec publication OutboxEvent {} (tentative {}/{}): {}",
                    event.getId(), nextRetry, MAX_RETRIES, reason);
        }
        outboxEventRepository.save(event);
    }
}
