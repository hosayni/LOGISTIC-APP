package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.InvoiceLineItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceLineItemRepository extends JpaRepository<InvoiceLineItem, Long> {
    List<InvoiceLineItem> findByInvoiceIdOrderById(Long invoiceId);
}
