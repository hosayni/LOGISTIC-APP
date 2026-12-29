package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.DriverIncident;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DriverIncidentRepository extends JpaRepository<DriverIncident, Long> {
    List<DriverIncident> findTop50ByOrderByReportedAtDesc();
}
