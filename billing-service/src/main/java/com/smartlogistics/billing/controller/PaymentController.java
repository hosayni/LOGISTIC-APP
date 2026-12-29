package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.PaymentDtos.*;
import com.smartlogistics.billing.service.PaymentService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse initiate(
            @Valid @RequestBody InitiatePaymentRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId) {
        return paymentService.initiate(request, role, clientId);
    }

    @GetMapping("/payments")
    public List<PaymentResponse> list(
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId) {
        return paymentService.listPayments(role, clientId);
    }

    @GetMapping("/payments/{id}")
    public PaymentResponse getById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId) {
        return paymentService.getById(id, role, clientId);
    }

    @GetMapping("/payments/{id}/receipt")
    public PaymentReceiptResponse getReceipt(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId) {
        return paymentService.getReceipt(id, role, clientId);
    }

    @GetMapping("/payments/shipment/{shipmentId}")
    public List<PaymentResponse> getByShipment(
            @PathVariable Long shipmentId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId) {
        return paymentService.getByShipment(shipmentId, role, clientId);
    }

    @PostMapping("/payments/{id}/simulate")
    public PaymentResponse simulate(
            @PathVariable Long id,
            @Valid @RequestBody SimulatePaymentActionRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId) {
        return paymentService.simulateOutcome(id, Boolean.TRUE.equals(request.succeed()), role, clientId);
    }

    @PostMapping("/payments/{id}/refund")
    public PaymentResponse refund(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return paymentService.refund(id, role);
    }

    @GetMapping("/public/pay/{token}")
    public PublicPaymentResponse getPublic(@PathVariable String token) {
        return paymentService.getPublicPayment(token);
    }

    @PostMapping("/public/pay/{token}/simulate")
    public PublicPaymentResponse simulatePublic(
            @PathVariable String token,
            @Valid @RequestBody SimulatePaymentActionRequest request) {
        return paymentService.simulatePublicOutcome(token, Boolean.TRUE.equals(request.succeed()));
    }
}
