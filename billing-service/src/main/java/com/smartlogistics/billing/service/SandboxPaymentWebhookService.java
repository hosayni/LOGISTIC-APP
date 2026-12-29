package com.smartlogistics.billing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.InvoiceRepository;
import com.smartlogistics.billing.repository.ProcessedWebhookEventRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SandboxPaymentWebhookService {
    private final ProcessedWebhookEventRepository events;
    private final InvoiceRepository invoices;
    private final ObjectMapper mapper;
    private final String secret;
    public SandboxPaymentWebhookService(ProcessedWebhookEventRepository events, InvoiceRepository invoices,
            ObjectMapper mapper, @Value("${billing.webhook.secret:}") String secret) {
        this.events=events; this.invoices=invoices; this.mapper=mapper; this.secret=secret;
    }

    @Transactional
    public boolean accept(byte[] rawBody, String signature) {
        verifySignature(rawBody, signature);
        try {
            JsonNode payload=mapper.readTree(rawBody);
            String eventId=requiredText(payload, "eventId");
            if (!payload.path("sandbox").asBoolean(false)
                    || !payload.hasNonNull("amount")
                    || !payload.get("amount").isNumber()
                    || payload.get("amount").decimalValue().signum() != 0)
                throw new IllegalArgumentException("Only zero-value sandbox payment events are accepted");
            long invoiceId=payload.path("invoiceId").asLong(0);
            if (invoiceId <= 0) throw new IllegalArgumentException("invoiceId is required");
            if (events.insertIfAbsent(eventId) == 0) return false;
            Invoice invoice=invoices.findForUpdate(invoiceId).orElseThrow(() -> new java.util.NoSuchElementException("Invoice not found"));
            if (invoice.status == Invoice.Status.PAID) return true;
            if (invoice.status != Invoice.Status.ISSUED) throw new IllegalStateException("Only an issued invoice can receive a sandbox payment");
            invoice.status=Invoice.Status.PAID; invoice.paidAt=LocalDateTime.now(); invoice.authorizePaymentConfirmation();
            invoices.save(invoice);
            return true;
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("Invalid webhook JSON", e);
        }
    }

    public String sign(byte[] rawBody) {
        if (secret == null || secret.isBlank()) throw new IllegalStateException("Sandbox webhook secret is not configured");
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(rawBody));
        } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException("HMAC-SHA256 is unavailable", e); }
    }

    private void verifySignature(byte[] body, String provided) {
        if (provided == null || provided.isBlank()) throw new IllegalArgumentException("X-Signature-HMAC is required");
        String normalized=provided.startsWith("sha256=") ? provided.substring(7) : provided;
        byte[] supplied;
        try { supplied=HexFormat.of().parseHex(normalized); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Malformed HMAC signature", e); }
        byte[] expected=HexFormat.of().parseHex(sign(body));
        if (!MessageDigest.isEqual(expected, supplied)) throw new IllegalArgumentException("Invalid webhook signature");
    }
    private static String requiredText(JsonNode node, String field) {
        String value=node.path(field).asText("");
        if (value.isBlank()) throw new IllegalArgumentException(field + " is required");
        return value;
    }
}
