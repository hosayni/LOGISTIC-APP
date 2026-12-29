package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "fuel_surcharge_index")
public class FuelSurchargeIndex {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public LocalDate effectiveFrom;
    public LocalDate effectiveTo;
    @Column(nullable = false, precision = 7, scale = 4) public BigDecimal surchargePercent;
    public FuelSurchargeIndex() {}
}
