package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.*;

import java.time.LocalDate;
import java.util.List;

public interface VehicleAnalyticsService {

    InspectionReportResponse submitInspection(Long vehicleId, InspectionReportRequest request);

    List<InspectionReportResponse> getInspections(Long vehicleId);

    InspectionDefectResponse resolveDefect(Long vehicleId, Long defectId);

    FuelLogResponse addFuelLog(Long vehicleId, FuelLogRequest request);

    List<FuelLogResponse> getFuelLogs(Long vehicleId);

    VehicleTcoResponse calculateTco(Long vehicleId, LocalDate from, LocalDate to);
}
