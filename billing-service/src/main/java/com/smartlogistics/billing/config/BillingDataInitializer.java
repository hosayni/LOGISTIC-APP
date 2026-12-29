package com.smartlogistics.billing.config;

import com.smartlogistics.billing.entity.TariffRule;
import com.smartlogistics.billing.repository.TariffRuleRepository;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("!test")
public class BillingDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(BillingDataInitializer.class);
    private final TariffRuleRepository tariffRules;

    public BillingDataInitializer(TariffRuleRepository tariffRules) {
        this.tariffRules = tariffRules;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedDefaultTariffIfAbsent();
    }

    public void seedDefaultTariffIfAbsent() {
        if (tariffRules.count() > 0) {
            return;
        }
        TariffRule rule = new TariffRule();
        rule.name = "Tarif Standard Maroc";
        rule.baseFee = new BigDecimal("25.00");
        rule.pricePerKg = new BigDecimal("2.00");
        rule.pricePerM3 = new BigDecimal("10.00");
        rule.pricePerKm = BigDecimal.ZERO;
        rule.expressMultiplier = new BigDecimal("1.50");
        rule.active = true;
        tariffRules.save(rule);
        log.info("Règle tarifaire par défaut créée : {} (pricePerKm=0)", rule.name);
    }
}
