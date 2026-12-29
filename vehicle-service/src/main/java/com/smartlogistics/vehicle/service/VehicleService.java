package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.MaintenanceLogRequest;
import com.smartlogistics.vehicle.dto.MaintenanceLogResponse;
import com.smartlogistics.vehicle.dto.VehicleRequest;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.entity.VehicleStatus;

import java.util.List;

public interface VehicleService {

    VehicleResponse createVehicle(VehicleRequest request);

    List<VehicleResponse> getAllVehicles();

    VehicleResponse getVehicleById(Long id);

    List<VehicleResponse> getAvailableVehicles(Double minWeight, Double minVolume);

    VehicleResponse updateVehicle(Long id, VehicleRequest request);

    VehicleResponse updateVehicleStatus(Long id, VehicleStatus newStatus);

    void deleteVehicle(Long id);

    MaintenanceLogResponse addMaintenanceLog(Long vehicleId, MaintenanceLogRequest request);

    List<MaintenanceLogResponse> getMaintenanceLogs(Long vehicleId);
}
