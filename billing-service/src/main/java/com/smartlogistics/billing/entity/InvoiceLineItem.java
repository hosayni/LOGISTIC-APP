package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "invoice_line_items")
public class InvoiceLineItem {
    public enum LineType { BASE_FREIGHT, FUEL_SURCHARGE, ACCESSORIAL }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public Long invoiceId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public LineType lineType;
    @Column(nullable = false) public String description;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal unitPrice;
    @Column(nullable = false, precision = 12, scale = 3) public BigDecimal quantity;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal lineTotalHt;
    @Column(nullable = false, precision = 6, scale = 3) public BigDecimal vatRate;
    public InvoiceLineItem() {}
}
