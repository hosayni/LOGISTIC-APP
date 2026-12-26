package com.smartlogistics.vehicle.mapper;

import com.smartlogistics.vehicle.dto.MaintenanceLogRequest;
import com.smartlogistics.vehicle.dto.MaintenanceLogResponse;
import com.smartlogistics.vehicle.dto.VehicleRequest;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.entity.MaintenanceLog;
import com.smartlogistics.vehicle.entity.Vehicle;
import com.smartlogistics.vehicle.entity.VehicleStatus;
import org.springframework.stereotype.Component;

@Component
public class VehicleMapper {

    public Vehicle toEntity(VehicleRequest request) {
        return Vehicle.builder()
                .licensePlate(request.licensePlate().trim().toUpperCase())
                .vin(request.vin() != null && !request.vin().isBlank() ? request.vin().trim().toUpperCase() : null)
                .type(request.type())
                .maxWeightKg(request.maxWeightKg())
                .maxVolumeM3(request.maxVolumeM3())
                .currentOdometerKm(request.currentOdometerKm() != null ? request.currentOdometerKm() : 0.0)
                .maxPayloadKg(request.maxPayloadKg() != null ? request.maxPayloadKg() : request.maxWeightKg())
                .cargoVolumeM3(request.cargoVolumeM3() != null ? request.cargoVolumeM3() : request.maxVolumeM3())
                .heightMeters(request.heightMeters())
                .requiredLicenseClass(request.requiredLicenseClass())
                .capabilities(request.capabilities() != null && !request.capabilities().isBlank()
                        ? request.capabilities().trim().toUpperCase()
                        : null)
                .status(request.status() != null ? request.status() : VehicleStatus.AVAILABLE)
                .build();
    }

    public void updateEntity(Vehicle vehicle, VehicleRequest request) {
        vehicle.setLicensePlate(request.licensePlate().trim().toUpperCase());
        vehicle.setType(request.type());
        vehicle.setMaxWeightKg(request.maxWeightKg());
        vehicle.setMaxVolumeM3(request.maxVolumeM3());
        if (request.vin() != null) {
            vehicle.setVin(request.vin().isBlank() ? null : request.vin().trim().toUpperCase());
        }
        if (request.currentOdometerKm() != null) {
            vehicle.setCurrentOdometerKm(request.currentOdometerKm());
        }
        if (request.maxPayloadKg() != null) {
            vehicle.setMaxPayloadKg(request.maxPayloadKg());
        }
        if (request.cargoVolumeM3() != null) {
            vehicle.setCargoVolumeM3(request.cargoVolumeM3());
        }
        if (request.heightMeters() != null) {
            vehicle.setHeightMeters(request.heightMeters());
        }
        if (request.requiredLicenseClass() != null) {
            vehicle.setRequiredLicenseClass(request.requiredLicenseClass());
        }
        if (request.capabilities() != null) {
            vehicle.setCapabilities(request.capabilities().isBlank() ? null : request.capabilities().trim().toUpperCase());
        }
        if (request.status() != null) {
            vehicle.setStatus(request.status());
        }
    }

    public VehicleResponse toResponse(Vehicle vehicle) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getLicensePlate(),
                vehicle.getType(),
                vehicle.getMaxWeightKg(),
                vehicle.getMaxVolumeM3(),
                vehicle.getStatus(),
                vehicle.getCreatedAt(),
                vehicle.getVin(),
                vehicle.getCurrentOdometerKm(),
                vehicle.getMaxPayloadKg() != null ? vehicle.getMaxPayloadKg() : vehicle.getMaxWeightKg(),
                vehicle.getCargoVolumeM3() != null ? vehicle.getCargoVolumeM3() : vehicle.getMaxVolumeM3(),
                vehicle.getHeightMeters(),
                vehicle.getRequiredLicenseClass(),
                vehicle.getCapabilities()
        );
    }

    public MaintenanceLog toMaintenanceEntity(MaintenanceLogRequest request, Vehicle vehicle) {
        return MaintenanceLog.builder()
                .date(request.date())
                .description(request.description().trim())
                .cost(request.cost())
                .vehicle(vehicle)
                .build();
    }

    public MaintenanceLogResponse toMaintenanceResponse(MaintenanceLog log) {
        return new MaintenanceLogResponse(
                log.getId(),
                log.getVehicle().getId(),
                log.getDate(),
                log.getDescription(),
                log.getCost()
        );
    }
}
