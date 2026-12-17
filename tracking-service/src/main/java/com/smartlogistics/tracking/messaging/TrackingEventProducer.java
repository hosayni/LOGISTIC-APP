package com.smartlogistics.tracking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.entity.TrackingEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

@Component
@RequiredArgsConstructor
@Slf4j
public class TrackingEventProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(TrackingEvent event) {
        try {
            String json = objectMapper.writeValueAsString(event);

            kafkaTemplate.send(
                "tracking-events",
                event.getShipmentId().toString(),
                json
            ).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Kafka publication failed", error);
                } else {
                    log.info("Tracking event published: {}", event.getId());
                }
            });

        } catch (Exception e) {
            log.error("Cannot publish tracking event", e);
        }
    }
}
