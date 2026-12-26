package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.ShipmentTrackingSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface ShipmentTrackingSummaryRepository
        extends JpaRepository<ShipmentTrackingSummary, Long> {

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("""
        update ShipmentTrackingSummary s
        set s.vehicleId = :vehicleId, s.latitude = :lat, s.longitude = :lng,
            s.speedKmh = :speed, s.positionRecordedAt = :recordedAt
        where s.shipmentId = :shipmentId
          and (s.positionRecordedAt is null or s.positionRecordedAt < :recordedAt)
          and s.currentStatus not in (com.smartlogistics.tracking.entity.TrackingStatus.DELIVERED,
                                    com.smartlogistics.tracking.entity.TrackingStatus.CANCELLED)
        """)
    int updatePosition(Long shipmentId, Long vehicleId, Double lat, Double lng, Double speed, java.time.Instant recordedAt);

    Optional<ShipmentTrackingSummary> findByTrackingCode(
        String trackingCode
    );
}
