package com.smartlogistics.billing.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.billing.client.ShipmentInfoClient;
import com.smartlogistics.billing.config.RabbitMQConfig;
import com.smartlogistics.billing.dto.PaymentDtos.*;
import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.entity.Payment;
import com.smartlogistics.billing.entity.PaymentOutboxEvent;
import com.smartlogistics.billing.repository.InvoiceRepository;
import com.smartlogistics.billing.repository.PaymentOutboxRepository;
import com.smartlogistics.billing.repository.PaymentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {

    public static final String ROUTING_KEY_PAYMENT_CONFIRMED = "payment.confirmed";

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final ShipmentInfoClient shipmentClient;
    private final CodLedgerService codLedger;
    private final PaymentProvider paymentProvider;
    private final RabbitTemplate rabbitTemplate;
    private final PaymentOutboxRepository paymentOutbox;
    private final ObjectMapper objectMapper;
    private final boolean simulationEnabled;
    private final long linkTtlHours;

    public PaymentService(
            PaymentRepository payments,
            InvoiceRepository invoices,
            ShipmentInfoClient shipmentClient,
            CodLedgerService codLedger,
            PaymentProvider paymentProvider,
            RabbitTemplate rabbitTemplate,
            boolean simulationEnabled,
            long linkTtlHours
    ) {
        this(payments, invoices, shipmentClient, codLedger, paymentProvider, rabbitTemplate,
                null, new ObjectMapper(), simulationEnabled, linkTtlHours);
    }

    @Autowired
    public PaymentService(
            PaymentRepository payments,
            InvoiceRepository invoices,
            ShipmentInfoClient shipmentClient,
            CodLedgerService codLedger,
            PaymentProvider paymentProvider,
            @Autowired(required = false) RabbitTemplate rabbitTemplate,
            @Autowired(required = false) PaymentOutboxRepository paymentOutbox,
            @Autowired(required = false) ObjectMapper objectMapper,
            @Value("${billing.payment.simulation-enabled:true}") boolean simulationEnabled,
            @Value("${billing.payment.link-ttl-hours:24}") long linkTtlHours
    ) {
        this.payments = payments;
        this.invoices = invoices;
        this.shipmentClient = shipmentClient;
        this.codLedger = codLedger;
        this.paymentProvider = paymentProvider;
        this.rabbitTemplate = rabbitTemplate;
        this.paymentOutbox = paymentOutbox;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.simulationEnabled = simulationEnabled;
        this.linkTtlHours = linkTtlHours > 0 ? linkTtlHours : 24;
    }

    @Transactional
    public PaymentResponse initiate(InitiatePaymentRequest req, String role, Long clientIdHeader) {
        assertSimulationEnabled();
        if ("DRIVER".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Un chauffeur ne peut pas initier de paiement");
        }
        String idemKey = (req.idempotencyKey() != null && !req.idempotencyKey().isBlank())
                ? req.idempotencyKey().trim()
                : "PAY-" + req.shipmentId() + "-" + req.purpose() + "-" + UUID.randomUUID();
        Optional<Payment> existingByKey = payments.findByIdempotencyKey(idemKey);
        if (existingByKey.isPresent()) {
            Payment found = existingByKey.get();
            assertOwnership(found, role, clientIdHeader);
            return PaymentResponse.from(found);
        }

        if (req.purpose() != Payment.Purpose.INVOICE
                && payments.existsByShipmentIdAndPurposeAndStatus(req.shipmentId(), req.purpose(), Payment.Status.PAID)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un paiement a déjà été confirmé pour cette expédition");
        }

        BigDecimal authoritativeAmount;
        String trackingCode = null;
        Long ownerClientId = null;
        Long effectiveShipmentId = req.shipmentId();

        if (req.purpose() == Payment.Purpose.INVOICE) {
            if (req.invoiceId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invoiceId obligatoire pour un paiement de facture");
            }
            Invoice invoice = invoices.findById(req.invoiceId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facture introuvable"));
            if (invoice.status == Invoice.Status.PAID) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette facture est déjà payée");
            }
            ownerClientId = invoice.clientId;
            if ("CLIENT".equals(role) && (clientIdHeader == null || !clientIdHeader.equals(ownerClientId))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé à cette facture");
            }
            if (req.shipmentId() != null && invoice.shipmentId != null && !req.shipmentId().equals(invoice.shipmentId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "L'expédition demandée ne correspond pas à la facture");
            }
            effectiveShipmentId = invoice.shipmentId;
            authoritativeAmount = (invoice.totalTtc != null && invoice.totalTtc.signum() > 0)
                    ? invoice.totalTtc
                    : invoice.amount;
            if (effectiveShipmentId != null) {
                trackingCode = shipmentClient.findById(effectiveShipmentId)
                        .map(ShipmentInfoClient.ShipmentBillingInfo::trackingCode)
                        .orElse(null);
            }
        } else {
            ShipmentInfoClient.ShipmentBillingInfo info = shipmentClient.findById(req.shipmentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Expédition introuvable"));
            ownerClientId = info.clientId();
            if ("CLIENT".equals(role) && (clientIdHeader == null || !clientIdHeader.equals(ownerClientId))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé à cette expédition");
            }
            trackingCode = info.trackingCode();
            if (req.purpose() == Payment.Purpose.COD) {
                if (!"COD".equalsIgnoreCase(info.paymentMode())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cette expédition n'est pas en mode COD");
                }
                authoritativeAmount = info.codAmount();
            } else {
                if ("COD".equalsIgnoreCase(info.paymentMode())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paiement SHIPPING_FEE refusé sur une expédition COD");
                }
                authoritativeAmount = info.shippingPrice();
            }
        }

        if (authoritativeAmount == null || authoritativeAmount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montant serveur indisponible ou nul pour cette expédition");
        }

        Payment payment = new Payment();
        payment.shipmentId = effectiveShipmentId;
        payment.trackingCode = trackingCode;
        payment.invoiceId = req.invoiceId();
        payment.clientId = ownerClientId;
        payment.purpose = req.purpose();
        payment.payerType = req.payerType() != null
                ? req.payerType()
                : (req.purpose() == Payment.Purpose.COD ? Payment.PayerType.RECIPIENT : Payment.PayerType.SENDER);
        payment.method = Payment.Method.SIMULATED_ONLINE;
        payment.amount = authoritativeAmount.setScale(2, RoundingMode.HALF_UP);
        payment.currency = "MAD";
        payment.status = Payment.Status.PENDING;
        payment.idempotencyKey = idemKey;
        payment.expiresAt = Instant.now().plus(Duration.ofHours(linkTtlHours));

        boolean needsPublicLink = payment.payerType == Payment.PayerType.RECIPIENT
                || payment.purpose == Payment.Purpose.COD
                || Boolean.TRUE.equals(req.generatePublicLink());
        if (needsPublicLink) {
            payment.publicToken = generateToken();
        }

        return PaymentResponse.from(payments.save(payment));
    }

    @Transactional
    public PaymentResponse simulateOutcome(Long paymentId, boolean succeed, String role, Long clientIdHeader) {
        assertSimulationEnabled();
        if ("DRIVER".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Un chauffeur ne peut pas confirmer de paiement");
        }
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paiement introuvable"));
        assertOwnership(payment, role, clientIdHeader);
        return PaymentResponse.from(applySimulation(payment, succeed));
    }

    @Transactional
    public PublicPaymentResponse simulatePublicOutcome(String token, boolean succeed) {
        assertSimulationEnabled();
        Payment payment = payments.findByPublicToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lien de paiement invalide"));
        return PublicPaymentResponse.from(applySimulation(payment, succeed));
    }

    @Transactional
    public PublicPaymentResponse getPublicPayment(String token) {
        Payment payment = payments.findByPublicToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lien de paiement invalide"));
        if (payment.status == Payment.Status.PENDING && isExpired(payment)) {
            payment.status = Payment.Status.EXPIRED;
            payments.save(payment);
        }
        return PublicPaymentResponse.from(payment);
    }

    @Transactional
    public PaymentResponse refund(Long paymentId, String role) {
        if (!"ADMIN".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seul un administrateur peut rembourser un paiement");
        }
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paiement introuvable"));
        if (payment.status != Payment.Status.PAID) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un paiement confirmé (PAID) peut être remboursé");
        }
        payment.status = Payment.Status.REFUNDED;
        payment.refundedAt = Instant.now();
        Payment saved = payments.save(payment);
        publishPaymentEvent(saved);
        return PaymentResponse.from(saved);
    }

    @Transactional
    public int refundPaidShippingFeesForShipment(Long shipmentId) {
        if (shipmentId == null) {
            return 0;
        }
        List<Payment> paidFees = payments.findByShipmentIdAndPurposeAndStatus(
                shipmentId, Payment.Purpose.SHIPPING_FEE, Payment.Status.PAID);
        int count = 0;
        for (Payment payment : paidFees) {
            payment.status = Payment.Status.REFUNDED;
            payment.refundedAt = Instant.now();
            Payment saved = payments.save(payment);
            publishPaymentEvent(saved);
            count++;
        }
        return count;
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listPayments(String role, Long clientIdHeader) {
        if ("ADMIN".equals(role)) {
            return payments.findAllByOrderByCreatedAtDesc().stream().map(PaymentResponse::from).toList();
        }
        if ("CLIENT".equals(role)) {
            if (clientIdHeader == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Profil client requis");
            }
            return payments.findByClientIdOrderByCreatedAtDesc(clientIdHeader).stream().map(PaymentResponse::from).toList();
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
    }

    @Transactional(readOnly = true)
    public PaymentResponse getById(Long paymentId, String role, Long clientIdHeader) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paiement introuvable"));
        assertOwnership(payment, role, clientIdHeader);
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public PaymentReceiptResponse getReceipt(Long paymentId, String role, Long clientIdHeader) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Paiement introuvable"));
        assertOwnership(payment, role, clientIdHeader);
        if (payment.status != Payment.Status.PAID && payment.status != Payment.Status.REFUNDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le reçu n'est disponible qu'après confirmation du paiement");
        }
        return PaymentReceiptResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getByShipment(Long shipmentId, String role, Long clientIdHeader) {
        List<Payment> list = payments.findByShipmentIdOrderByCreatedAtDesc(shipmentId);
        if ("CLIENT".equals(role)) {
            if (clientIdHeader == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Profil client requis");
            }
            boolean foreign = list.stream().anyMatch(p -> !clientIdHeader.equals(p.clientId));
            if (foreign) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé aux paiements d'un autre client");
            }
        } else if (!"ADMIN".equals(role) && !"DRIVER".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
        }
        return list.stream().map(PaymentResponse::from).toList();
    }

    private Payment applySimulation(Payment payment, boolean succeed) {
        if (payment.status == Payment.Status.PAID) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Double paiement refusé : transaction déjà confirmée");
        }
        if (payment.status == Payment.Status.REFUNDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Transaction déjà remboursée");
        }
        if (isExpired(payment)) {
            payment.status = Payment.Status.EXPIRED;
            payments.save(payment);
            throw new ResponseStatusException(HttpStatus.GONE, "Lien de paiement expiré");
        }
        if (payment.purpose != Payment.Purpose.INVOICE
                && payments.existsByShipmentIdAndPurposeAndStatus(payment.shipmentId, payment.purpose, Payment.Status.PAID)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un autre paiement a déjà été confirmé pour cette expédition");
        }

        PaymentProvider.SimulationOutcome outcome = paymentProvider.execute(payment, succeed);
        payment.providerReference = outcome.reference();

        if (!outcome.success()) {
            payment.status = Payment.Status.FAILED;
            return payments.save(payment);
        }

        payment.status = Payment.Status.PAID;
        payment.paidAt = Instant.now();
        Payment saved = payments.save(payment);

        if (saved.invoiceId != null) {
            invoices.findForUpdate(saved.invoiceId).ifPresent(inv -> {
                if (inv.status == Invoice.Status.ISSUED) {
                    inv.authorizePaymentConfirmation();
                    inv.status = Invoice.Status.PAID;
                    inv.paidAt = LocalDateTime.now();
                    invoices.save(inv);
                } else if (inv.status == Invoice.Status.PENDING) {
                    inv.status = Invoice.Status.PAID;
                    inv.paidAt = LocalDateTime.now();
                    invoices.save(inv);
                }
            });
        }

        if (saved.purpose == Payment.Purpose.COD && saved.trackingCode != null && !saved.trackingCode.isBlank()) {
            codLedger.recordOnlineCodPayment(saved.trackingCode, saved.shipmentId, saved.amount);
        }

        publishPaymentEvent(saved);
        return saved;
    }

    private void publishPaymentEvent(Payment payment) {
        if (payment.shipmentId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", UUID.randomUUID().toString());
        payload.put("paymentId", payment.id);
        payload.put("shipmentId", payment.shipmentId);
        payload.put("trackingCode", payment.trackingCode);
        payload.put("purpose", payment.purpose != null ? payment.purpose.name() : null);
        payload.put("payerType", payment.payerType != null ? payment.payerType.name() : null);
        payload.put("amount", payment.amount);
        payload.put("currency", payment.currency);
        payload.put("status", payment.status.name());
        payload.put("paidAt", payment.paidAt != null ? payment.paidAt.toString() : null);

        if (paymentOutbox != null) {
            try {
                PaymentOutboxEvent event = new PaymentOutboxEvent();
                event.paymentId = payment.id;
                event.shipmentId = payment.shipmentId;
                event.routingKey = ROUTING_KEY_PAYMENT_CONFIRMED;
                event.payloadJson = objectMapper.writeValueAsString(payload);
                event.status = PaymentOutboxEvent.Status.PENDING;
                event.nextAttemptAt = Instant.now();
                paymentOutbox.save(event);
                log.info("Événement {} enregistré en outbox pour shipmentId={} status={}",
                        ROUTING_KEY_PAYMENT_CONFIRMED, payment.shipmentId, payment.status);
                return;
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("Impossible de sérialiser l'événement payment.confirmed", ex);
            }
        }

        if (rabbitTemplate == null) {
            return;
        }
        try {
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.EXCHANGE_NOTIFICATIONS,
                    ROUTING_KEY_PAYMENT_CONFIRMED,
                    payload
            );
            log.info("Événement {} publié pour shipmentId={} status={}",
                    ROUTING_KEY_PAYMENT_CONFIRMED, payment.shipmentId, payment.status);
        } catch (RuntimeException ex) {
            log.warn("Échec publication {} pour paymentId={} : {}",
                    ROUTING_KEY_PAYMENT_CONFIRMED, payment.id, ex.getMessage());
        }
    }

    private void assertSimulationEnabled() {
        if (!simulationEnabled) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le mode paiement simulé est désactivé");
        }
    }

    private void assertOwnership(Payment payment, String role, Long clientIdHeader) {
        if ("ADMIN".equals(role)) {
            return;
        }
        if ("CLIENT".equals(role) && clientIdHeader != null && clientIdHeader.equals(payment.clientId)) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à ce paiement");
    }

    private boolean isExpired(Payment payment) {
        return payment.expiresAt != null && Instant.now().isAfter(payment.expiresAt);
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
