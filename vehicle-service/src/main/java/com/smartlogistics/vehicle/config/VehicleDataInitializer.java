package com.smartlogistics.vehicle.config;

import com.smartlogistics.vehicle.entity.Vehicle;
import com.smartlogistics.vehicle.entity.VehicleDocument;
import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import com.smartlogistics.vehicle.entity.VehicleStatus;
import com.smartlogistics.vehicle.entity.VehicleType;
import com.smartlogistics.vehicle.repository.VehicleDocumentRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class VehicleDataInitializer implements CommandLineRunner {

    private final VehicleRepository vehicleRepository;
    private final VehicleDocumentRepository vehicleDocumentRepository;

    @Override
    @Transactional
    public void run(String... args) {
        seedVehicleWithDocs("12345-A-6", VehicleType.VAN, 1500.0, 12.0);
        seedVehicleWithDocs("67890-B-1", VehicleType.TRUCK, 8000.0, 40.0);
    }

    private void seedVehicleWithDocs(String plate, VehicleType type, double maxWeightKg, double maxVolumeM3) {
        if (vehicleRepository.existsByLicensePlateIgnoreCase(plate)) {
            return;
        }

        Vehicle vehicle = Vehicle.builder()
                .licensePlate(plate)
                .type(type)
                .maxWeightKg(maxWeightKg)
                .maxVolumeM3(maxVolumeM3)
                .status(VehicleStatus.AVAILABLE)
                .build();

        Vehicle saved = vehicleRepository.save(vehicle);

        LocalDate issueDate = LocalDate.now().minusMonths(2);
        LocalDate expiryDate = LocalDate.now().plusYears(1);

        vehicleDocumentRepository.save(VehicleDocument.builder()
                .vehicleId(saved.getId())
                .docType(VehicleDocumentType.INSURANCE)
                .referenceNumber("INS-" + plate)
                .issueDate(issueDate)
                .expiryDate(expiryDate)
                .storageKey("seed/" + plate + "/insurance.pdf")
                .build());

        vehicleDocumentRepository.save(VehicleDocument.builder()
                .vehicleId(saved.getId())
                .docType(VehicleDocumentType.TECHNICAL_INSPECTION)
                .referenceNumber("CT-" + plate)
                .issueDate(issueDate)
                .expiryDate(expiryDate)
                .storageKey("seed/" + plate + "/technical-inspection.pdf")
                .build());

        log.info("Véhicule de démonstration créé : id={}, plate={}, type={} (documents conformes)",
                saved.getId(), saved.getLicensePlate(), saved.getType());
    }
}
