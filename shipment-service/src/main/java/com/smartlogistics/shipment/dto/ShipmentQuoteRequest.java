package com.smartlogistics.shipment.dto;

import com.smartlogistics.shipment.entity.Priority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record ShipmentQuoteRequest(
        Priority priority,

        @NotEmpty(message = "Au moins un colis est requis pour le devis")
        @Valid
        List<ParcelRequest> parcels
) {
}
