package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.PaymentStatus;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import java.util.Locale;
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
            target = PaymentStatus.valueOf(String.valueOf(rawStatus).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            log.warn("Statut de paiement inconnu dans payment.confirmed : {}", rawStatus);
            return;
        }
        Object rawPurpose = payload.get("purpose");
        String purpose = rawPurpose != null ? String.valueOf(rawPurpose).trim().toUpperCase(Locale.ROOT) : "";

        shipmentRepository.findById(shipmentId).ifPresentOrElse(shipment -> {
            switch (purpose) {
                case "SHIPPING_FEE", "INVOICE" -> shipment.applyShippingFeeStatus(target);
                case "COD" -> {
                    if (shipment.getPaymentMode() != PaymentMode.COD) {
                        log.warn("Événement COD ignoré pour l'expédition #{} en mode {}", shipmentId, shipment.getPaymentMode());
                        return;
                    }
                    shipment.applyCodStatus(target);
                }
                case "" -> {
                    if (shipment.getPaymentMode() == PaymentMode.COD) {
                        shipment.applyCodStatus(target);
                    } else {
                        shipment.applyShippingFeeStatus(target);
                    }
                }
                default -> {
                    log.warn("Purpose inconnu '{}' dans payment.confirmed pour shipmentId={}", purpose, shipmentId);
                    return;
                }
            }
            shipmentRepository.save(shipment);
            log.info("Statut paiement expédition #{} mis à jour [purpose={}, status={}, shippingFeeStatus={}, codStatus={}]",
                    shipmentId, purpose.isEmpty() ? "LEGACY" : purpose, target,
                    shipment.effectiveShippingFeeStatus(), shipment.effectiveCodStatus());
        }, () -> log.warn("Expédition #{} introuvable pour payment.confirmed", shipmentId));
    }
}
