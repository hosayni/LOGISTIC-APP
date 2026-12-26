package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.VehicleDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface VehicleDocumentRepository extends JpaRepository<VehicleDocument, Long> {

    List<VehicleDocument> findByVehicleIdOrderByExpiryDateAsc(Long vehicleId);

    List<VehicleDocument> findByExpiryDateLessThanEqual(LocalDate date);
}
