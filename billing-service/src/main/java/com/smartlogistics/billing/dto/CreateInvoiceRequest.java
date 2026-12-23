package com.smartlogistics.billing.dto;
import jakarta.validation.constraints.*; import java.math.BigDecimal;
public record CreateInvoiceRequest(@NotBlank String invoiceNumber,@NotNull Long shipmentId,@NotNull Long clientId,@NotNull @PositiveOrZero BigDecimal amount,@NotBlank String currency){}
