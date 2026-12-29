package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.BankTransferProof;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankTransferProofRepository extends JpaRepository<BankTransferProof, Long> {
    List<BankTransferProof> findByInvoiceIdOrderByUploadedAtDesc(Long invoiceId);
    boolean existsByInvoiceId(Long invoiceId);
}
