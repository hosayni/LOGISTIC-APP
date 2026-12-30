package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.PaymentStatus;
import com.smartlogistics.shipment.entity.ProcessedPaymentEvent;
import com.smartlogistics.shipment.repository.ProcessedPaymentEventRepository;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
public class PaymentConfirmedListener {

    private static final int MAX_FALLBACK_KEYS = 1000;

    private final ShipmentRepository shipmentRepository;
    private final ProcessedPaymentEventRepository processedEvents;
    private final Set<String> fallbackSeenKeys = Collections.synchronizedSet(
            Collections.newSetFromMap(new LinkedHashMap<>(256, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_FALLBACK_KEYS;
                }
            }));

    public PaymentConfirmedListener(ShipmentRepository shipmentRepository) {
        this(shipmentRepository, null);
    }

    @Autowired
    public PaymentConfirmedListener(
            ShipmentRepository shipmentRepository,
            @Autowired(required = false) ProcessedPaymentEventRepository processedEvents) {
        this.shipmentRepository = shipmentRepository;
        this.processedEvents = processedEvents;
    }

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

        String dedupKey = resolveDedupKey(payload, purpose, target);
        if (dedupKey != null && isAlreadyProcessed(dedupKey)) {
            log.debug("Événement payment.confirmed ignoré (doublon idempotent) : key={}", dedupKey);
            return;
        }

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
            if (dedupKey != null) {
                markProcessed(dedupKey);
            }
            log.info("Statut paiement expédition #{} mis à jour [purpose={}, status={}, shippingFeeStatus={}, codStatus={}]",
                    shipmentId, purpose.isEmpty() ? "LEGACY" : purpose, target,
                    shipment.effectiveShippingFeeStatus(), shipment.effectiveCodStatus());
        }, () -> log.warn("Expédition #{} introuvable pour payment.confirmed", shipmentId));
    }

    private String resolveDedupKey(Map<String, Object> payload, String purpose, PaymentStatus target) {
        Object rawEventId = payload.get("eventId");
        if (rawEventId != null) {
            String eventId = String.valueOf(rawEventId).trim();
            if (!eventId.isEmpty()) {
                return "EVENT:" + eventId;
            }
        }
        Object rawPaymentId = payload.get("paymentId");
        if (rawPaymentId != null) {
            String paymentId = String.valueOf(rawPaymentId).trim();
            if (!paymentId.isEmpty()) {
                return "PAY:" + paymentId + ":" + (purpose.isEmpty() ? "LEGACY" : purpose) + ":" + target.name();
            }
        }
        return null;
    }

    private boolean isAlreadyProcessed(String dedupKey) {
        if (processedEvents != null) {
            return processedEvents.existsById(dedupKey);
        }
        return fallbackSeenKeys.contains(dedupKey);
    }

    private void markProcessed(String dedupKey) {
        if (processedEvents != null) {
            processedEvents.save(new ProcessedPaymentEvent(dedupKey, Instant.now()));
        } else {
            fallbackSeenKeys.add(dedupKey);
        }
    }
}
