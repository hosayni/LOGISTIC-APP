package com.smartlogistics.billing.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "invoice_sequences", uniqueConstraints = @UniqueConstraint(columnNames = {"fiscalYear", "seriesPrefix"}))
public class InvoiceSequence {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public int fiscalYear;
    @Column(nullable = false, length = 3) public String seriesPrefix;
    @Column(nullable = false) public long lastNumber;
    public InvoiceSequence() {}
    public InvoiceSequence(int fiscalYear, String seriesPrefix, long lastNumber) {
        this.fiscalYear = fiscalYear; this.seriesPrefix = seriesPrefix; this.lastNumber = lastNumber;
    }
}
