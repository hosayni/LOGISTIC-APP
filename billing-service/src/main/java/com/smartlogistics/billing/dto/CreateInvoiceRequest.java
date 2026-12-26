package com.smartlogistics.billing.dto;
import jakarta.validation.constraints.*; import java.math.BigDecimal;
public record CreateInvoiceRequest(@NotBlank String invoiceNumber,@NotNull Long shipmentId,@NotNull Long clientId,@NotNull @PositiveOrZero BigDecimal amount,@NotBlank String currency,String clientIce,String clientEmail) {
    public CreateInvoiceRequest(String invoiceNumber, Long shipmentId, Long clientId, BigDecimal amount, String currency) {
        this(invoiceNumber, shipmentId, clientId, amount, currency, null, null);
    }
    public CreateInvoiceRequest(String invoiceNumber, Long shipmentId, Long clientId, BigDecimal amount, String currency, String clientIce) {
        this(invoiceNumber, shipmentId, clientId, amount, currency, clientIce, null);
    }
}
