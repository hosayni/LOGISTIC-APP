package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.ShipmentNotificationEvent;
import com.smartlogistics.shipment.entity.NotificationLog;
import com.smartlogistics.shipment.repository.NotificationLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShipmentNotificationConsumer {

    private final NotificationLogRepository notificationLogRepository;

    @RabbitListener(queues = {
            RabbitMQConfig.QUEUE_SHIPMENT_CREATED,
            RabbitMQConfig.QUEUE_SHIPMENT_STATUS,
            RabbitMQConfig.QUEUE_SHIPMENT_DELIVERED,
            RabbitMQConfig.QUEUE_SHIPMENT_DELAYED
    })
    public void handleShipmentNotification(ShipmentNotificationEvent event) {
        if (event == null || event.trackingCode() == null) {
            throw new IllegalArgumentException("Événement de notification invalide -> routage vers DLQ");
        }
        NotificationLog logEntry = NotificationLog.builder()
                .shipmentId(event.shipmentId())
                .trackingCode(event.trackingCode())
                .clientId(event.clientId())
                .routingKey(event.routingKey())
                .status(event.newStatus())
                .message(event.message())
                .createdAt(event.timestamp())
                .build();
        notificationLogRepository.save(logEntry);
        log.info("Notification enregistrée depuis RabbitMQ [trackingCode={}, status={}]",
                event.trackingCode(), event.newStatus());
    }
}
