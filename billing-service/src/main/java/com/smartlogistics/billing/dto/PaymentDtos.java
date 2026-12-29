package com.smartlogistics.billing.dto;

import com.smartlogistics.billing.entity.Payment;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {

    private PaymentDtos() {}

    public record InitiatePaymentRequest(
            @NotNull Long shipmentId,
            Long invoiceId,
            Payment.PayerType payerType,
            @NotNull Payment.Purpose purpose,
            String idempotencyKey,
            Boolean generatePublicLink
    ) {}

    public record SimulatePaymentActionRequest(
            @NotNull Boolean succeed
    ) {}

    public record PaymentResponse(
            Long id,
            Long shipmentId,
            String trackingCode,
            Long invoiceId,
            Long clientId,
            Payment.PayerType payerType,
            Payment.Purpose purpose,
            Payment.Method method,
            BigDecimal amount,
            String currency,
            Payment.Status status,
            String idempotencyKey,
            String publicToken,
            Instant expiresAt,
            Instant paidAt,
            Instant refundedAt,
            String providerReference,
            Instant createdAt,
            boolean simulationMode
    ) {
        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(
                    p.id, p.shipmentId, p.trackingCode, p.invoiceId, p.clientId,
                    p.payerType, p.purpose, p.method, p.amount, p.currency, p.status,
                    p.idempotencyKey, p.publicToken, p.expiresAt, p.paidAt, p.refundedAt,
                    p.providerReference, p.createdAt, true
            );
        }
    }

    public record PublicPaymentResponse(
            String trackingCode,
            Payment.Purpose purpose,
            Payment.PayerType payerType,
            BigDecimal amount,
            String currency,
            Payment.Status status,
            Instant expiresAt,
            Instant paidAt,
            String providerReference,
            boolean simulationMode
    ) {
        public static PublicPaymentResponse from(Payment p) {
            return new PublicPaymentResponse(
                    p.trackingCode, p.purpose, p.payerType, p.amount, p.currency,
                    p.status, p.expiresAt, p.paidAt, p.providerReference, true
            );
        }
    }

    public record PaymentReceiptResponse(
            Long paymentId,
            String providerReference,
            String trackingCode,
            Payment.Purpose purpose,
            Payment.PayerType payerType,
            BigDecimal amount,
            String currency,
            Payment.Status status,
            Instant paidAt,
            Instant refundedAt,
            String notice
    ) {
        public static PaymentReceiptResponse from(Payment p) {
            return new PaymentReceiptResponse(
                    p.id, p.providerReference, p.trackingCode, p.purpose, p.payerType,
                    p.amount, p.currency, p.status, p.paidAt, p.refundedAt,
                    "REÇU DE SIMULATION — Aucun argent réel n'a été débité."
            );
        }
    }
}
