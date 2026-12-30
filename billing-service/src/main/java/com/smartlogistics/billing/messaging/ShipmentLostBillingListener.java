package com.smartlogistics.billing.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.smartlogistics.billing.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "billing.rabbitmq.enabled", havingValue = "true")
public class ShipmentLostBillingListener {

    private static final Logger log = LoggerFactory.getLogger(ShipmentLostBillingListener.class);

    @RabbitListener(queues = RabbitMQConfig.QUEUE_BILLING_LOST)
    public void onShipmentLost(ShipmentLostEvent event) {
        if (event == null || event.shipmentId() == null) {
            return;
        }
        log.warn("Expédition perdue signalée à la facturation : shipmentId={}, trackingCode={}",
                event.shipmentId(), event.trackingCode());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentLostEvent(Long shipmentId, String trackingCode, String newStatus) {}
}
