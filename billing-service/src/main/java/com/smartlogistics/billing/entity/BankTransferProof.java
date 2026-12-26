package com.smartlogistics.billing.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "bank_transfer_proofs")
public class BankTransferProof {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false) public Long invoiceId;
    @Column(nullable = false, unique = true) public String storageKey;
    @Column(nullable = false) public String contentType;
    @Column(nullable = false, updatable = false) public LocalDateTime uploadedAt = LocalDateTime.now();
    public BankTransferProof() {}
    public BankTransferProof(Long invoiceId, String storageKey, String contentType) {
        this.invoiceId=invoiceId; this.storageKey=storageKey; this.contentType=contentType; this.uploadedAt=LocalDateTime.now();
    }
    @PreUpdate public void immutableUpdate() { throw new IllegalStateException("Bank transfer proofs are immutable"); }
    @PreRemove public void immutableDelete() { throw new IllegalStateException("Bank transfer proofs cannot be deleted"); }
}
