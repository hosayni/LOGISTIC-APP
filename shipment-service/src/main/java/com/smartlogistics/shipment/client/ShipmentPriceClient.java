package com.smartlogistics.shipment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;

@FeignClient(name = "billing-service")
public interface ShipmentPriceClient {
    record Metrics(BigDecimal weightKg, BigDecimal volumeM3, BigDecimal distanceKm, String priority) {}
    @PostMapping("/api/billing/internal/price")
    BigDecimal price(@RequestBody Metrics metrics);
}
