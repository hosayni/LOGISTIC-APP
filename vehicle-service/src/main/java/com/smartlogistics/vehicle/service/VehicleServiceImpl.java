package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.MaintenanceLogRequest;
import com.smartlogistics.vehicle.dto.MaintenanceLogResponse;
import com.smartlogistics.vehicle.dto.VehicleRequest;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.entity.MaintenanceLog;
import com.smartlogistics.vehicle.entity.Vehicle;
import com.smartlogistics.vehicle.entity.VehicleStatus;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.exception.DuplicateResourceException;
import com.smartlogistics.vehicle.exception.ResourceNotFoundException;
import com.smartlogistics.vehicle.mapper.VehicleMapper;
import com.smartlogistics.vehicle.repository.MaintenanceLogRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VehicleServiceImpl implements VehicleService {

    private final VehicleRepository vehicleRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final VehicleMapper vehicleMapper;

    @Override
    @Transactional
    public VehicleResponse createVehicle(VehicleRequest request) {
        String plate = request.licensePlate().trim().toUpperCase();
        if (vehicleRepository.existsByLicensePlateIgnoreCase(plate)) {
            throw new DuplicateResourceException("Un véhicule avec l'immatriculation '" + plate + "' existe déjà");
        }
        Vehicle vehicle = vehicleMapper.toEntity(request);
        return vehicleMapper.toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    public List<VehicleResponse> getAllVehicles() {
        return vehicleRepository.findAll().stream()
                .map(vehicleMapper::toResponse)
                .toList();
    }

    @Override
    public VehicleResponse getVehicleById(Long id) {
        return vehicleMapper.toResponse(findVehicleOrThrow(id));
    }

    @Override
    public List<VehicleResponse> getAvailableVehicles(Double minWeight, Double minVolume) {
        return vehicleRepository.findAvailableByCapacity(VehicleStatus.AVAILABLE, minWeight, minVolume).stream()
                // Règle métier défensive : un véhicule en MAINTENANCE ne peut jamais être retourné comme disponible
                .filter(v -> v.getStatus() == VehicleStatus.AVAILABLE)
                .filter(v -> minWeight == null || v.getMaxWeightKg() >= minWeight)
                .filter(v -> minVolume == null || v.getMaxVolumeM3() >= minVolume)
                .map(vehicleMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public VehicleResponse updateVehicle(Long id, VehicleRequest request) {
        Vehicle vehicle = findVehicleOrThrow(id);
        String plate = request.licensePlate().trim().toUpperCase();
        if (vehicleRepository.existsByLicensePlateIgnoreCaseAndIdNot(plate, id)) {
            throw new DuplicateResourceException("Un autre véhicule utilise déjà l'immatriculation '" + plate + "'");
        }
        if (vehicle.getStatus() == VehicleStatus.MAINTENANCE && request.status() == VehicleStatus.IN_USE) {
            throw new BusinessRuleException(
                    "Le véhicule '" + vehicle.getLicensePlate() + "' est en MAINTENANCE et ne peut pas passer en IN_USE."
            );
        }
        vehicleMapper.updateEntity(vehicle, request);
        return vehicleMapper.toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public VehicleResponse updateVehicleStatus(Long id, VehicleStatus newStatus) {
        Vehicle vehicle = vehicleRepository.lockForStatusChange(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicule inconnu #" + id));
        if (newStatus == VehicleStatus.IN_USE && vehicle.getStatus() == VehicleStatus.IN_USE)
            throw new BusinessRuleException("Vehicule deja reserve");
        if (vehicle.getStatus() == VehicleStatus.MAINTENANCE && newStatus == VehicleStatus.IN_USE) {
            throw new BusinessRuleException(
                    "Le véhicule '" + vehicle.getLicensePlate() + "' est en MAINTENANCE et ne peut pas être affecté (IN_USE)."
            );
        }
        vehicle.setStatus(newStatus);
        return vehicleMapper.toResponse(vehicleRepository.save(vehicle));
    }

    @Override
    @Transactional
    public MaintenanceLogResponse addMaintenanceLog(Long vehicleId, MaintenanceLogRequest request) {
        Vehicle vehicle = findVehicleOrThrow(vehicleId);
        MaintenanceLog logEntry = vehicleMapper.toMaintenanceEntity(request, vehicle);
        MaintenanceLog saved = maintenanceLogRepository.save(logEntry);

        // Mettre automatiquement le véhicule en MAINTENANCE pour empêcher son affectation
        if (vehicle.getStatus() != VehicleStatus.MAINTENANCE) {
            vehicle.setStatus(VehicleStatus.MAINTENANCE);
            vehicleRepository.save(vehicle);
            log.info("Véhicule {} ({}) basculé automatiquement en MAINTENANCE", vehicle.getId(), vehicle.getLicensePlate());
        }
        return vehicleMapper.toMaintenanceResponse(saved);
    }

    @Override
    public List<MaintenanceLogResponse> getMaintenanceLogs(Long vehicleId) {
        findVehicleOrThrow(vehicleId);
        return maintenanceLogRepository.findByVehicleIdOrderByDateDescIdDesc(vehicleId).stream()
                .map(vehicleMapper::toMaintenanceResponse)
                .toList();
    }

    private Vehicle findVehicleOrThrow(Long id) {
        return vehicleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable avec l'id : " + id));
    }
}
