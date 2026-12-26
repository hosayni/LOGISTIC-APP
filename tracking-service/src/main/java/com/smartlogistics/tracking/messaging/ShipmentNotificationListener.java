package com.smartlogistics.tracking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.service.ShipmentIntegrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "tracking.shipment.sync.enabled", havingValue = "true")
public class ShipmentNotificationListener {
    private final ShipmentIntegrationService integration;
    private final ObjectMapper mapper;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "tracking.shipment.events.v1", durable = "true"),
            exchange = @Exchange(value = "logistics.notifications.exchange", type = "topic", durable = "true"),
            key = "notification.shipment.#"))
    public void receive(Message message) throws Exception {
        integration.receive(mapper.readValue(message.getBody(), ShipmentIntegrationService.ShipmentNotification.class));
    }
}
