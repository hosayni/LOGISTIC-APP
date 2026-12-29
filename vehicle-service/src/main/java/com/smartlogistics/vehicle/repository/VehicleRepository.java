package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.Vehicle;
import com.smartlogistics.vehicle.entity.VehicleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    java.util.Optional<Vehicle> lockForStatusChange(@Param("id") Long id);

    boolean existsByLicensePlateIgnoreCase(String licensePlate);

    boolean existsByLicensePlateIgnoreCaseAndIdNot(String licensePlate, Long id);

    List<Vehicle> findByStatus(VehicleStatus status);

    @Query("""
            SELECT v FROM Vehicle v
            WHERE v.status = :status
              AND (:minWeight IS NULL OR v.maxWeightKg >= :minWeight)
              AND (:minVolume IS NULL OR v.maxVolumeM3 >= :minVolume)
            ORDER BY v.maxWeightKg ASC, v.maxVolumeM3 ASC
            """)
    List<Vehicle> findAvailableByCapacity(
            @Param("status") VehicleStatus status,
            @Param("minWeight") Double minWeight,
            @Param("minVolume") Double minVolume
    );
}
