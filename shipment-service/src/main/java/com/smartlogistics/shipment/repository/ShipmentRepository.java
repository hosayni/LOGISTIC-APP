package com.smartlogistics.shipment.repository;

import com.smartlogistics.shipment.entity.Shipment;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    Optional<Shipment> findByTrackingCode(String trackingCode);

    boolean existsByTrackingCode(String trackingCode);

    @Query("""
            SELECT s FROM Shipment s
            WHERE (:status IS NULL OR s.status = :status)
              AND (:clientId IS NULL OR s.clientId = :clientId)
              AND (:trackingCode IS NULL OR LOWER(s.trackingCode) LIKE LOWER(CONCAT('%', :trackingCode, '%')))
            ORDER BY s.createdAt DESC
            """)
    Page<Shipment> findByFilters(
            @Param("status") ShipmentStatus status,
            @Param("clientId") Long clientId,
            @Param("trackingCode") String trackingCode,
            Pageable pageable
    );
}
