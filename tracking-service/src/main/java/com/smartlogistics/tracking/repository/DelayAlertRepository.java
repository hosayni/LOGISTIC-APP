package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.DelayAlert;
import com.smartlogistics.tracking.entity.TrackingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface DelayAlertRepository
        extends JpaRepository<DelayAlert, Long> {

    java.util.Optional<DelayAlert> findByShipmentIdAndStatus(Long shipmentId, TrackingStatus status);

    boolean existsByShipmentIdAndStatus(
        Long shipmentId,
        TrackingStatus status
    );

    List<DelayAlert> findByResolvedFalseOrderByDetectedAtDesc();

    List<DelayAlert> findByShipmentIdOrderByDetectedAtDesc(
        Long shipmentId
    );
}
