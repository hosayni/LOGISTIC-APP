package com.smartlogistics.billing.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "shipping_zones", uniqueConstraints = @UniqueConstraint(columnNames = "code"))
public class ShippingZone {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, unique = true) public String code;
    @Column(nullable = false) public String city;
    public ShippingZone() {}
    public ShippingZone(String code, String city) { this.code = code; this.city = city; }
}
