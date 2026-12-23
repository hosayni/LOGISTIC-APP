package com.smartlogistics.billing.repository;
import com.smartlogistics.billing.entity.*; import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface InvoiceRepository extends JpaRepository<Invoice,Long>{ List<Invoice> findByClientIdOrderByIssuedAtDesc(Long clientId); }
