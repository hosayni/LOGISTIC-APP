package com.smartlogistics.billing.messaging;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.billing.config.RabbitMQConfig;
import com.smartlogistics.billing.entity.PaymentOutboxEvent;
import com.smartlogistics.billing.repository.PaymentOutboxRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(PaymentOutboxRelay.class);
    private static final long MAX_FAILURE_HOURS = 24;
    private static final long BASE_BACKOFF_SECONDS = 30;
    private static final long MAX_BACKOFF_SECONDS = 1800;

    private final PaymentOutboxRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Autowired
    public PaymentOutboxRelay(
            PaymentOutboxRepository outboxRepository,
            @Autowired(required = false) RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void relayPendingEvents() {
        if (rabbitTemplate == null) {
            return;
        }
        List<PaymentOutboxEvent> due = outboxRepository.findDueEvents(
                PaymentOutboxEvent.Status.PENDING, Instant.now(), PageRequest.of(0, 50));
        for (PaymentOutboxEvent event : due) {
            publishSingle(event);
        }
    }

    public void publishSingle(PaymentOutboxEvent event) {
        if (rabbitTemplate == null) {
            return;
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(
                    event.payloadJson, new TypeReference<LinkedHashMap<String, Object>>() {});
            parsed.putIfAbsent("eventId", event.id != null ? event.id.toString() : null);
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.EXCHANGE_NOTIFICATIONS,
                    event.routingKey,
                    parsed);
            event.status = PaymentOutboxEvent.Status.PUBLISHED;
            event.publishedAt = Instant.now();
            event.lastError = null;
            outboxRepository.save(event);
            log.debug("PaymentOutboxEvent {} publié sur {}", event.id, event.routingKey);
        } catch (Exception ex) {
            markRetryOrFailed(event, ex.getMessage());
        }
    }

    private void markRetryOrFailed(PaymentOutboxEvent event, String reason) {
        int nextRetry = event.retryCount + 1;
        event.retryCount = nextRetry;
        event.lastError = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        Instant now = Instant.now();
        if (event.createdAt != null && event.createdAt.plus(Duration.ofHours(MAX_FAILURE_HOURS)).isBefore(now)) {
            event.status = PaymentOutboxEvent.Status.FAILED;
            log.error("PaymentOutboxEvent {} marqué FAILED après 24h ({} tentatives) : {}",
                    event.id, nextRetry, reason);
        } else {
            long delaySeconds = Math.min(MAX_BACKOFF_SECONDS, BASE_BACKOFF_SECONDS * (1L << Math.min(nextRetry - 1, 6)));
            event.nextAttemptAt = now.plusSeconds(delaySeconds);
            log.warn("Échec publication PaymentOutboxEvent {} (tentative {}, prochain essai dans {}s) : {}",
                    event.id, nextRetry, delaySeconds, reason);
        }
        outboxRepository.save(event);
    }
}
