package com.smartlogistics.tracking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.entity.DelayAlert;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class DelayAlertProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(DelayAlert alert) {
        try {
            String json = objectMapper.writeValueAsString(alert);

            kafkaTemplate.send(
                "delay-alerts",
                alert.getShipmentId().toString(),
                json
            ).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Delay alert publication failed", error);
                } else {
                    log.info("Delay alert published: {}", alert.getId());
                }
            });

        } catch (Exception e) {
            log.error("Cannot publish delay alert", e);
        }
    }
}
