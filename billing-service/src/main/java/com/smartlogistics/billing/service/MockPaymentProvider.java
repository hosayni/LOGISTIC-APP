package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.Payment;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class MockPaymentProvider implements PaymentProvider {

    @Override
    public SimulationOutcome execute(Payment payment, boolean succeed) {
        String shortId = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        if (succeed) {
            return new SimulationOutcome(
                    true,
                    "SIM-" + shortId,
                    "Paiement simulé accepté (aucun débit réel effectué)."
            );
        }
        return new SimulationOutcome(
                false,
                "SIM-FAIL-" + shortId,
                "Paiement simulé refusé (scénario d'échec testé)."
        );
    }
}
