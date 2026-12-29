package com.smartlogistics.billing.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.billing.service.SandboxPaymentWebhookService;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!prod")
@RequestMapping("/api/billing")
public class SandboxPaymentController {
    private final SandboxPaymentWebhookService webhook;
    private final ObjectMapper mapper;
    public SandboxPaymentController(SandboxPaymentWebhookService webhook, ObjectMapper mapper) { this.webhook=webhook; this.mapper=mapper; }

    @PostMapping(value="/webhooks/sandbox-payment", consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> receive(@RequestBody byte[] rawBody,
            @RequestHeader("X-Signature-HMAC") String signature) {
        boolean fresh=webhook.accept(rawBody, signature);
        return ResponseEntity.ok(Map.of("accepted", true, "duplicate", !fresh));
    }

    @PostMapping("/sandbox/simulate-payment/{invoiceId}")
    public ResponseEntity<Map<String, Object>> simulate(@PathVariable Long invoiceId,
            @RequestHeader("X-User-Role") String role) throws java.io.IOException {
        if (!"ADMIN".equals(role)) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "ADMIN role required");
        byte[] body=mapper.writeValueAsBytes(Map.of("eventId", UUID.randomUUID().toString(), "invoiceId", invoiceId,
                "amount", 0, "currency", "MAD", "sandbox", true));
        boolean fresh=webhook.accept(body, webhook.sign(body));
        return ResponseEntity.ok(Map.of("accepted", true, "duplicate", !fresh, "invoiceId", invoiceId, "amount", "0.00 MAD"));
    }
}
