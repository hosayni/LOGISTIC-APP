package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.DriverShift;
import com.smartlogistics.driver.entity.ShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DriverShiftRepository extends JpaRepository<DriverShift, Long> {

    List<DriverShift> findByDriverIdOrderByClockInAtDesc(Long driverId);

    Optional<DriverShift> findFirstByDriverIdAndStatusOrderByClockInAtDesc(Long driverId, ShiftStatus status);

    List<DriverShift> findByDriverIdAndClockInAtGreaterThanEqual(Long driverId, Instant since);
}
