package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.DeliveryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, Long> {

    List<DeliveryAttempt> findByAssignmentIdOrderByAttemptNumberAsc(Long assignmentId);

    int countByShipmentId(Long shipmentId);
}
