package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.Payment;

public interface PaymentProvider {
    record SimulationOutcome(boolean success, String reference, String message) {}
    SimulationOutcome execute(Payment payment, boolean succeed);
}
