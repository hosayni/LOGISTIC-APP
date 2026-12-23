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
                .type(request.type())
                .maxWeightKg(request.maxWeightKg())
                .maxVolumeM3(request.maxVolumeM3())
                .status(request.status() != null ? request.status() : VehicleStatus.AVAILABLE)
                .build();
    }

    public void updateEntity(Vehicle vehicle, VehicleRequest request) {
        vehicle.setLicensePlate(request.licensePlate().trim().toUpperCase());
        vehicle.setType(request.type());
        vehicle.setMaxWeightKg(request.maxWeightKg());
        vehicle.setMaxVolumeM3(request.maxVolumeM3());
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
                vehicle.getCreatedAt()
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
