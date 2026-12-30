package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.Payment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    Optional<Payment> findByPublicToken(String publicToken);
    List<Payment> findByShipmentIdOrderByCreatedAtDesc(Long shipmentId);
    List<Payment> findByShipmentIdAndPurposeAndStatus(Long shipmentId, Payment.Purpose purpose, Payment.Status status);
    List<Payment> findByClientIdOrderByCreatedAtDesc(Long clientId);
    List<Payment> findAllByOrderByCreatedAtDesc();
    boolean existsByShipmentIdAndPurposeAndStatus(Long shipmentId, Payment.Purpose purpose, Payment.Status status);
}
