package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.TrackingEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TrackingEventRepository
        extends JpaRepository<TrackingEvent, Long> {

    boolean existsByShipmentIdAndStatusAndTimestamp(Long shipmentId, com.smartlogistics.tracking.entity.TrackingStatus status, java.time.Instant timestamp);

    List<TrackingEvent> findByShipmentIdOrderByTimestampAsc(
        Long shipmentId
    );

    List<TrackingEvent> findByTrackingCodeOrderByTimestampAsc(
        String trackingCode
    );
}
