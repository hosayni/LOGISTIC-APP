package com.smartlogistics.billing.entity;
import jakarta.persistence.*; import java.math.BigDecimal;
@Entity public class TariffRule { @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id; @Column(nullable=false) public String name; public BigDecimal baseFee=BigDecimal.ZERO,pricePerKg=BigDecimal.ZERO,pricePerM3=BigDecimal.ZERO,pricePerKm=BigDecimal.ZERO,expressMultiplier=BigDecimal.ONE; public boolean active=true; public TariffRule(){} }
