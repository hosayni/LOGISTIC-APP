package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.ShipmentNotificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShipmentEventProducer {

    private final RabbitTemplate rabbitTemplate;

    public void publishNotification(ShipmentNotificationEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.EXCHANGE_NOTIFICATIONS,
                    event.routingKey(),
                    event
            );
            log.info("Événement RabbitMQ publié [routingKey={}, trackingCode={}]",
                    event.routingKey(), event.trackingCode());
        } catch (Exception ex) {
            log.warn("Impossible de publier l'événement RabbitMQ [routingKey={}, trackingCode={}]: {}",
                    event.routingKey(), event.trackingCode(), ex.getMessage());
        }
    }
}
