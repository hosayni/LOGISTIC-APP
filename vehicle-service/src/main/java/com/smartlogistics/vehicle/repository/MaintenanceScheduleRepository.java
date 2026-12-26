package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.MaintenanceSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaintenanceScheduleRepository extends JpaRepository<MaintenanceSchedule, Long> {

    List<MaintenanceSchedule> findByActiveTrue();

    List<MaintenanceSchedule> findByVehicleIdOrderByCreatedAtDesc(Long vehicleId);
}
