package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.Assignment;
import com.smartlogistics.driver.entity.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    List<Assignment> findByDriverIdOrderByAssignedAtDesc(Long driverId);

    List<Assignment> findAllByOrderByAssignedAtDesc();

    Optional<Assignment> findByIdempotencyKey(String idempotencyKey);

    long countByRoutePlanIdAndStatus(Long routePlanId, AssignmentStatus status);

    boolean existsByDriverIdAndStatus(Long driverId, AssignmentStatus status);

    boolean existsByVehicleIdAndStatus(Long vehicleId, AssignmentStatus status);

    boolean existsByShipmentIdAndStatus(Long shipmentId, AssignmentStatus status);
}
