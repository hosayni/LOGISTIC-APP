package com.smartlogistics.billing.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.smartlogistics.billing.config.RabbitMQConfig;
import com.smartlogistics.billing.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "billing.rabbitmq.enabled", havingValue = "true")
public class ShipmentCancelledBillingListener {

    private static final Logger log = LoggerFactory.getLogger(ShipmentCancelledBillingListener.class);
    private final PaymentService paymentService;

    public ShipmentCancelledBillingListener(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @RabbitListener(queues = RabbitMQConfig.QUEUE_BILLING_CANCELLED)
    public void onShipmentCancelled(ShipmentCancelledEvent event) {
        if (event == null || event.shipmentId() == null) {
            return;
        }
        int refunded = paymentService.refundPaidShippingFeesForShipment(event.shipmentId());
        log.info("Annulation expédition #{} traitée : {} paiement(s) remboursé(s)", event.shipmentId(), refunded);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentCancelledEvent(Long shipmentId, String trackingCode, String newStatus) {}
}
