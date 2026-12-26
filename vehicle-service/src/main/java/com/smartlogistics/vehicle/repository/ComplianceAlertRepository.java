package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.ComplianceAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplianceAlertRepository extends JpaRepository<ComplianceAlert, Long> {

    boolean existsByDocumentIdAndReminderOffsetDays(Long documentId, Integer reminderOffsetDays);

    List<ComplianceAlert> findByVehicleIdOrderByCreatedAtDesc(Long vehicleId);
}
