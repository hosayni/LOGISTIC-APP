package com.smartlogistics.driver.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;

@FeignClient(name = "billing-service")
public interface BillingClient {
    record Receipt(String trackingNumber, Long shipmentId, Long driverId, BigDecimal amount) {}

    @PostMapping("/api/billing/cod/internal/receipt")
    void confirm(@RequestBody Receipt receipt);
}
