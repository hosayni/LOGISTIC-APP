package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.FuelLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface FuelLogRepository extends JpaRepository<FuelLog, Long> {

    List<FuelLog> findByVehicleIdOrderByFilledAtDescIdDesc(Long vehicleId);

    List<FuelLog> findByVehicleIdAndFilledAtBetweenOrderByOdometerKmAscFilledAtAsc(
            Long vehicleId,
            LocalDate from,
            LocalDate to
    );
}
