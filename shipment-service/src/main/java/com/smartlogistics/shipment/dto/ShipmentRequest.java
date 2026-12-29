package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.Priority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ShipmentRequest(
        @NotNull(message = "L'identifiant client est obligatoire")
        Long clientId,

        @NotBlank(message = "L'adresse d'origine est obligatoire")
        String originAddress,

        @NotBlank(message = "L'adresse de destination est obligatoire")
        String destinationAddress,

        @NotNull(message = "La priorité est obligatoire")
        Priority priority,

        LocalDate estimatedDelivery,

        @NotEmpty(message = "Au moins un colis est requis")
        @Valid
        List<ParcelRequest> parcels,

        PaymentMode paymentMode,

        BigDecimal codAmount,
        @jakarta.validation.constraints.Email @jakarta.validation.constraints.Size(max = 254) String recipientEmail
) {
    public ShipmentRequest(Long clientId, String originAddress, String destinationAddress, Priority priority,
                           LocalDate estimatedDelivery, List<ParcelRequest> parcels, PaymentMode paymentMode, BigDecimal codAmount) {
        this(clientId, originAddress, destinationAddress, priority, estimatedDelivery, parcels, paymentMode, codAmount, null);
    }
    public ShipmentRequest forClient(Long id) {
        return new ShipmentRequest(id, originAddress, destinationAddress, priority, estimatedDelivery, parcels, paymentMode, codAmount, recipientEmail);
    }
    public ShipmentRequest(
            Long clientId,
            String originAddress,
            String destinationAddress,
            Priority priority,
            LocalDate estimatedDelivery,
            List<ParcelRequest> parcels
    ) {
        this(clientId, originAddress, destinationAddress, priority, estimatedDelivery, parcels, PaymentMode.PREPAID, null);
    }
}
