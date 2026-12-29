package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.entity.PaymentStatus;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentConfirmedListener {

    private final ShipmentRepository shipmentRepository;

    @RabbitListener(queues = RabbitMQConfig.QUEUE_PAYMENT_CONFIRMED)
    @Transactional
    public void onPaymentEvent(Map<String, Object> payload) {
        if (payload == null) {
            return;
        }
        Object rawShipmentId = payload.get("shipmentId");
        Object rawStatus = payload.get("status");
        if (rawShipmentId == null || rawStatus == null) {
            log.warn("Événement payment.confirmed ignoré : champs manquants {}", payload);
            return;
        }
        Long shipmentId = rawShipmentId instanceof Number num
                ? num.longValue()
                : Long.valueOf(String.valueOf(rawShipmentId));
        PaymentStatus target;
        try {
            target = PaymentStatus.valueOf(String.valueOf(rawStatus).toUpperCase());
        } catch (IllegalArgumentException ex) {
            log.warn("Statut de paiement inconnu dans payment.confirmed : {}", rawStatus);
            return;
        }

        shipmentRepository.findById(shipmentId).ifPresentOrElse(shipment -> {
            shipment.setPaymentStatus(target);
            shipmentRepository.save(shipment);
            log.info("Statut de paiement expédition #{} mis à jour -> {}", shipmentId, target);
        }, () -> log.warn("Expédition #{} introuvable pour payment.confirmed", shipmentId));
    }
}
