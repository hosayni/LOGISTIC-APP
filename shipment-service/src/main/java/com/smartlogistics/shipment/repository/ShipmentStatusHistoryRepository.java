package com.smartlogistics.shipment.repository;

import com.smartlogistics.shipment.entity.ShipmentStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShipmentStatusHistoryRepository extends JpaRepository<ShipmentStatusHistory, Long> {

    List<ShipmentStatusHistory> findByShipmentIdOrderByOccurredAtAsc(Long shipmentId);

    Optional<ShipmentStatusHistory> findTopByShipmentIdOrderByOccurredAtDesc(Long shipmentId);
}
