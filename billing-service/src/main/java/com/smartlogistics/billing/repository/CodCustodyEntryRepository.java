package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.CodCustodyEntry;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodCustodyEntryRepository extends JpaRepository<CodCustodyEntry, Long> {
    Optional<CodCustodyEntry> findFirstByTrackingNumberOrderByIdDesc(String trackingNumber);
    List<CodCustodyEntry> findByTrackingNumberOrderById(String trackingNumber);
    boolean existsByTrackingNumberAndStatus(String trackingNumber, CodCustodyEntry.Status status);
}
