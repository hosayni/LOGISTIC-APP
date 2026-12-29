package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "merchant_remittance_batches", uniqueConstraints = @UniqueConstraint(columnNames = "batchNumber"))
public class MerchantRemittanceBatch {
    public enum Status { DRAFT, APPROVED, PAID }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public Long merchantId;
    @Column(nullable = false, unique = true) public String batchNumber;
    @Column(nullable = false, precision = 14, scale = 2) public BigDecimal grossCodCollected;
    @Column(nullable = false, precision = 14, scale = 2) public BigDecimal totalDeliveryFees;
    @Column(nullable = false, precision = 14, scale = 2) public BigDecimal totalRtoFees;
    @Column(nullable = false, precision = 14, scale = 2) public BigDecimal netPayoutAmount;
    @Column(nullable = false, length = 24) public String bankRib24;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public Status status = Status.DRAFT;
    public MerchantRemittanceBatch() {}
}
