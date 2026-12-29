package com.smartlogistics.billing.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.smartlogistics.billing.config.RabbitMQConfig;
import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "billing.rabbitmq.enabled", havingValue = "true")
public class ShipmentDeliveredBillingListener {

    private static final Logger log = LoggerFactory.getLogger(ShipmentDeliveredBillingListener.class);
    private final InvoiceRepository invoices;

    public ShipmentDeliveredBillingListener(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @RabbitListener(queues = RabbitMQConfig.QUEUE_BILLING_DELIVERED)
    @Transactional
    public void onShipmentDelivered(ShipmentDeliveredEvent event) {
        if (event == null || event.shipmentId() == null || event.trackingCode() == null) {
            log.warn("Événement livraison ignoré (données incomplètes) : {}", event);
            return;
        }
        if (!"DELIVERED".equalsIgnoreCase(event.newStatus())) {
            return;
        }
        if (invoices.existsByShipmentIdAndDocumentType(event.shipmentId(), Invoice.DocumentType.INVOICE)) {
            log.info("Facture déjà existante pour shipmentId={} (idempotence)", event.shipmentId());
            return;
        }

        BigDecimal baseAmount = event.shippingPrice();
        if (baseAmount == null || baseAmount.signum() <= 0 || event.clientId() == null) {
            throw new org.springframework.amqp.AmqpRejectAndDontRequeueException(
                    "Tarification manuelle requise pour " + event.trackingCode());
        }

        BigDecimal ht = baseAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal vat20 = ht.multiply(new BigDecimal("0.20")).setScale(2, RoundingMode.HALF_UP);
        Invoice invoice = new Invoice();
        invoice.invoiceNumber = "AUTO-" + event.trackingCode();
        invoice.shipmentId = event.shipmentId();
        invoice.clientId = event.clientId();
        invoice.amount = ht;
        invoice.totalHt = ht;
        invoice.vatAmount20 = vat20;
        invoice.vatAmount10 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        invoice.vatAmount = vat20;
        invoice.totalTtc = ht.add(vat20);
        invoice.currency = "MAD";
        invoice.documentType = Invoice.DocumentType.INVOICE;
        invoice.status = Invoice.Status.PENDING;
        invoice.issuedAt = LocalDateTime.now();
        invoice.dueDate = LocalDate.now().plusDays(30);
        invoices.save(invoice);

        log.info("Facture automatique {} créée pour l'expédition livrée {} (client={})",
                invoice.invoiceNumber, event.trackingCode(), event.clientId());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentDeliveredEvent(
            Long shipmentId,
            String trackingCode,
            Long clientId,
            String newStatus,
            String priority, BigDecimal shippingPrice
    ) {}
}
