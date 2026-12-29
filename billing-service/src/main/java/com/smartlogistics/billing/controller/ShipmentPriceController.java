package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.CalculateRequest;
import com.smartlogistics.billing.repository.TariffRuleRepository;
import com.smartlogistics.billing.service.TariffService;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;

@RestController
public class ShipmentPriceController {
    private final TariffRuleRepository rules;
    private final TariffService tariffs;

    public ShipmentPriceController(TariffRuleRepository rules, TariffService tariffs) {
        this.rules = rules;
        this.tariffs = tariffs;
    }

    @PostMapping("/api/billing/internal/price")
    public BigDecimal price(@Valid @RequestBody CalculateRequest request) {
        var active = rules.findByActiveTrue();
        if (active.size() != 1) return null;
        var rate = active.get(0);
        // Distance is unavailable at creation. A kilometre-based tariff requires review.
        if (rate.pricePerKm.signum() != 0) return null;
        return tariffs.calculate(request, rate);
    }
}
