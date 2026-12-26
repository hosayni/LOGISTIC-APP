package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.InspectionReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InspectionReportRepository extends JpaRepository<InspectionReport, Long> {

    List<InspectionReport> findByVehicleIdOrderBySubmittedAtDesc(Long vehicleId);
}
