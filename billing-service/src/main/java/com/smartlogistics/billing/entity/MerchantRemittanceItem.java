package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "merchant_remittance_items", uniqueConstraints = @UniqueConstraint(columnNames = "trackingNumber"))
public class MerchantRemittanceItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public Long batchId;
    @Column(nullable = false, unique = true) public String trackingNumber;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal codAmount;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal deliveryFee;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal rtoFee;
    public MerchantRemittanceItem() {}
}
