package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "rate_brackets")
public class RateBracket {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public String originZoneCode;
    @Column(nullable = false) public String destZoneCode;
    @Column(nullable = false) public int priority;
    @Column(nullable = false, precision = 10, scale = 3) public BigDecimal minWeightKg;
    @Column(nullable = false, precision = 10, scale = 3) public BigDecimal maxWeightKg;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal basePrice;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal perExtraKgPrice;
    public RateBracket() {}
}
