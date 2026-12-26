package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.GeofenceZone;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface GeofenceZoneRepository extends JpaRepository<GeofenceZone, Long> {
    List<GeofenceZone> findByShipmentIdOrShipmentIdIsNull(Long shipmentId);
}
