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

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Shipment s where s.id=:id")
    Optional<Shipment> lockShipment(@Param("id") Long id);

    Optional<Shipment> findByTrackingCode(String trackingCode);

    boolean existsByTrackingCode(String trackingCode);

    @Query("""
            SELECT s FROM Shipment s
            WHERE (:status IS NULL OR s.status = :status)
              AND (:clientId IS NULL OR s.clientId = :clientId)
              AND (:driverUserId IS NULL OR s.driverUserId = :driverUserId)
              AND (:trackingCode = '' OR LOWER(s.trackingCode) LIKE LOWER(CONCAT('%', :trackingCode, '%')))
            ORDER BY s.createdAt DESC
            """)
    Page<Shipment> findByFilters(
            @Param("status") ShipmentStatus status,
            @Param("clientId") Long clientId,
            @Param("driverUserId") Long driverUserId,
            @Param("trackingCode") String trackingCode,
            Pageable pageable
    );

    default Page<Shipment> findByFilters(
            ShipmentStatus status,
            Long clientId,
            String trackingCode,
            Pageable pageable
    ) {
        return findByFilters(status, clientId, null, trackingCode, pageable);
    }
}
