package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.DefectSeverity;
import com.smartlogistics.vehicle.entity.InspectionDefect;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InspectionDefectRepository extends JpaRepository<InspectionDefect, Long> {

    boolean existsByInspectionReportVehicleIdAndSeverityAndResolvedFalse(Long vehicleId, DefectSeverity severity);

    Optional<InspectionDefect> findByIdAndInspectionReportVehicleId(Long defectId, Long vehicleId);
}
