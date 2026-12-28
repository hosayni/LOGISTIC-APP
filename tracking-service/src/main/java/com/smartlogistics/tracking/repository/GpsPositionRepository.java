package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.GpsPosition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import java.util.List;

public interface GpsPositionRepository extends JpaRepository<GpsPosition, Long> {
    List<GpsPosition> findByShipmentIdOrderByRecordedAtDesc(Long shipmentId, Pageable pageable);
}
