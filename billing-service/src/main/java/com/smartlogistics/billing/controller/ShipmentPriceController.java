package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.CalculateRequest;
import com.smartlogistics.billing.repository.TariffRuleRepository;
import com.smartlogistics.billing.service.TariffService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

@RestController
public class ShipmentPriceController {
    private static final Logger log = LoggerFactory.getLogger(ShipmentPriceController.class);
    private final TariffRuleRepository rules;
    private final TariffService tariffs;

    public ShipmentPriceController(TariffRuleRepository rules, TariffService tariffs) {
        this.rules = rules;
        this.tariffs = tariffs;
    }

    @PostMapping("/api/billing/internal/price")
    public BigDecimal price(@Valid @RequestBody CalculateRequest request) {
        var active = rules.findByActiveTrue();
        if (active.isEmpty()) {
            log.warn("Tarification automatique indisponible : aucun tarif actif (0). Utilisez POST /api/shipments/{{id}}/reprice après activation.");
            return null;
        }
        if (active.size() > 1) {
            log.warn("Tarification automatique indisponible : plusieurs tarifs actifs ({} trouvés, 1 attendu). Utilisez POST /api/shipments/{{id}}/reprice.", active.size());
            return null;
        }
        var rate = active.get(0);
        // Distance is unavailable at creation. A kilometre-based tariff requires review.
        if (rate.pricePerKm.signum() != 0) {
            log.warn("Tarification automatique indisponible : le tarif actif #{} a pricePerKm={} (!= 0). Distance absente à la création — utilisez POST /api/shipments/{{id}}/reprice.", rate.id, rate.pricePerKm);
            return null;
        }
        return tariffs.calculate(request, rate);
    }
}
