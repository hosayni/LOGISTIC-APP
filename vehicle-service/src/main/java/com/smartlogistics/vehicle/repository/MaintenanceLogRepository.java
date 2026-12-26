package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.MaintenanceLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface MaintenanceLogRepository extends JpaRepository<MaintenanceLog, Long> {

    List<MaintenanceLog> findByVehicleIdOrderByDateDescIdDesc(Long vehicleId);

    List<MaintenanceLog> findByVehicleIdAndDateBetween(Long vehicleId, LocalDate from, LocalDate to);
}
