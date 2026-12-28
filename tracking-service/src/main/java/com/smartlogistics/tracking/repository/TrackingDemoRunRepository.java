package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.TrackingDemoRun;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TrackingDemoRunRepository extends JpaRepository<TrackingDemoRun, Long> {
    List<TrackingDemoRun> findTop50ByOrderByCreatedAtDesc();
}
