package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.ShipmentIntegrationService;
import com.smartlogistics.driver.client.VehicleIntegrationService;
import com.smartlogistics.driver.dto.AssignmentRequest;
import com.smartlogistics.driver.dto.AssignmentResponse;
import com.smartlogistics.driver.dto.VehicleDto;
import com.smartlogistics.driver.entity.Assignment;
import com.smartlogistics.driver.entity.AssignmentStatus;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentServiceImpl implements AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final DriverRepository driverRepository;
    private final VehicleIntegrationService vehicleIntegrationService;
    private final ShipmentIntegrationService shipmentIntegrationService;
    private final DriverMapper driverMapper;

    @Override
    @Transactional
    public AssignmentResponse createAssignment(AssignmentRequest request) {
        Driver driver = driverRepository.findById(request.driverId())
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + request.driverId()));

        if (driver.getStatus() != DriverStatus.AVAILABLE) {
            throw new BusinessRuleException(
                    "Le chauffeur '" + driver.getFullName() + "' n'est pas disponible (statut actuel : " + driver.getStatus() + ")"
            );
        }

        if (assignmentRepository.existsByDriverIdAndStatus(request.driverId(), AssignmentStatus.ACTIVE)) {
            throw new BusinessRuleException("Le chauffeur #" + request.driverId() + " a déjà une affectation active");
        }

        if (assignmentRepository.existsByVehicleIdAndStatus(request.vehicleId(), AssignmentStatus.ACTIVE)) {
            throw new BusinessRuleException("Le véhicule #" + request.vehicleId() + " est déjà engagé dans une affectation active");
        }

        if (assignmentRepository.existsByShipmentIdAndStatus(request.shipmentId(), AssignmentStatus.ACTIVE)) {
            throw new BusinessRuleException("L'expédition #" + request.shipmentId() + " est déjà affectée");
        }

        // Vérification synchrone résiliente de la disponibilité du véhicule (OpenFeign + Resilience4j)
        VehicleDto vehicle = vehicleIntegrationService.getVehicleById(request.vehicleId());
        if (vehicle == null || !vehicle.isAvailable()) {
            String currentStatus = vehicle != null ? vehicle.status() : "INCONNU";
            throw new BusinessRuleException(
                    "Le véhicule #" + request.vehicleId() + " n'est pas disponible (statut actuel : " + currentStatus + ")"
            );
        }

        // Mise à jour synchrone résiliente du statut du véhicule -> IN_USE
        vehicleIntegrationService.updateVehicleStatus(request.vehicleId(), "IN_USE");

        // Mise à jour synchrone résiliente du statut de l'expédition -> ASSIGNED
        shipmentIntegrationService.assignShipment(request.shipmentId());

        // Mise à jour locale du chauffeur -> ON_DELIVERY et persistance de l'affectation
        driver.setStatus(DriverStatus.ON_DELIVERY);
        driverRepository.save(driver);

        Assignment assignment = Assignment.builder()
                .driverId(request.driverId())
                .vehicleId(request.vehicleId())
                .shipmentId(request.shipmentId())
                .status(AssignmentStatus.ACTIVE)
                .notes(request.notes())
                .assignedAt(Instant.now())
                .build();

        Assignment saved = assignmentRepository.save(assignment);
        log.info("Affectation #{} créée (chauffeur={}, véhicule={}, expédition={})",
                saved.getId(), saved.getDriverId(), saved.getVehicleId(), saved.getShipmentId());
        return driverMapper.toResponse(saved);
    }

    @Override
    public List<AssignmentResponse> getAllAssignments() {
        return assignmentRepository.findAllByOrderByAssignedAtDesc().stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    public List<AssignmentResponse> getAssignmentsByDriver(Long driverId) {
        if (!driverRepository.existsById(driverId)) {
            throw new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + driverId);
        }
        return assignmentRepository.findByDriverIdOrderByAssignedAtDesc(driverId).stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public AssignmentResponse completeAssignment(Long id) {
        Assignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + id));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Impossible de clôturer l'affectation #" + id + " (statut actuel : " + assignment.getStatus() + ")"
            );
        }

        // Libération automatique du véhicule via vehicle-service (protégé par Resilience4j)
        vehicleIntegrationService.updateVehicleStatus(assignment.getVehicleId(), "AVAILABLE");

        // Libération automatique du chauffeur -> AVAILABLE
        Driver driver = driverRepository.findById(assignment.getDriverId())
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + assignment.getDriverId()));
        driver.setStatus(DriverStatus.AVAILABLE);
        driverRepository.save(driver);

        assignment.setStatus(AssignmentStatus.COMPLETED);
        assignment.setCompletedAt(Instant.now());

        Assignment saved = assignmentRepository.save(assignment);
        log.info("Affectation #{} clôturée — chauffeur #{} et véhicule #{} libérés",
                saved.getId(), saved.getDriverId(), saved.getVehicleId());
        return driverMapper.toResponse(saved);
    }
}
