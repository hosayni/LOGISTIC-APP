package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "cod_custody_entries", uniqueConstraints = @UniqueConstraint(columnNames = {"trackingNumber", "status"}))
public class CodCustodyEntry {
    public enum Status { COLLECTED, HANDED_OVER, DEPOSITED }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public String trackingNumber;
    @Column(nullable = false) public Long shipmentId;
    @Column(nullable = false) public String fromAccount;
    @Column(nullable = false) public String toAccount;
    @Column(nullable = false, precision = 12, scale = 2) public BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public Status status;
    @Column(nullable = false, updatable = false) public LocalDateTime recordedAt = LocalDateTime.now();
    @PreUpdate public void immutableUpdate() { throw new IllegalStateException("COD custody ledger entries are immutable"); }
    @PreRemove public void immutableDelete() { throw new IllegalStateException("COD custody ledger entries cannot be deleted"); }
    public CodCustodyEntry() {}
    public CodCustodyEntry(String trackingNumber, Long shipmentId, String fromAccount, String toAccount,
            BigDecimal amount, Status status) {
        this.trackingNumber=trackingNumber; this.shipmentId=shipmentId; this.fromAccount=fromAccount;
        this.toAccount=toAccount; this.amount=amount; this.status=status; this.recordedAt=LocalDateTime.now();
    }
}
