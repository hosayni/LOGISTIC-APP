package com.smartlogistics.shipment.repository;

import com.smartlogistics.shipment.entity.ReturnRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    boolean existsByReturnShipmentIdAndStatus(Long returnShipmentId, com.smartlogistics.shipment.entity.ReturnStatus status);

    List<ReturnRequest> findByOriginalShipmentIdOrderByCreatedAtDesc(Long originalShipmentId);
}
