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
    private static final BigDecimal DEFAULT_STANDARD_FEE = new BigDecimal("25.00");
    private static final BigDecimal EXPRESS_MULTIPLIER = new BigDecimal("1.50");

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
        if (event.newStatus() != null && !"DELIVERED".equalsIgnoreCase(event.newStatus())) {
            return;
        }
        if (invoices.existsByShipmentIdAndDocumentType(event.shipmentId(), Invoice.DocumentType.INVOICE)) {
            log.info("Facture déjà existante pour shipmentId={} (idempotence)", event.shipmentId());
            return;
        }

        BigDecimal baseAmount = "EXPRESS".equalsIgnoreCase(event.priority())
                ? DEFAULT_STANDARD_FEE.multiply(EXPRESS_MULTIPLIER).setScale(2, RoundingMode.HALF_UP)
                : DEFAULT_STANDARD_FEE;

        Invoice invoice = new Invoice();
        invoice.invoiceNumber = "AUTO-" + event.trackingCode();
        invoice.shipmentId = event.shipmentId();
        invoice.clientId = event.clientId();
        invoice.amount = baseAmount;
        invoice.totalHt = baseAmount;
        invoice.totalTtc = baseAmount;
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
            String priority
    ) {}
}
