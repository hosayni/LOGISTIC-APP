package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.MaintenanceScheduleRequest;
import com.smartlogistics.vehicle.dto.MaintenanceScheduleResponse;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.dto.WorkOrderResponse;
import com.smartlogistics.vehicle.entity.LicenseClass;

import java.time.LocalDate;
import java.util.List;

public interface PreventiveMaintenanceService {

    VehicleResponse updateOdometer(Long vehicleId, Double newOdometerKm);

    MaintenanceScheduleResponse createSchedule(MaintenanceScheduleRequest request);

    List<WorkOrderResponse> getWorkOrders(Long vehicleId);

    List<VehicleResponse> getEligibleVehicles(Double minPayloadKg, LicenseClass licenseClass, String capability);

    int evaluatePreventiveMaintenance(LocalDate referenceDate);
}
