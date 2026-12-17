package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.ShipmentTrackingSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface ShipmentTrackingSummaryRepository
        extends JpaRepository<ShipmentTrackingSummary, Long> {

    Optional<ShipmentTrackingSummary> findByTrackingCode(
        String trackingCode
    );
}
