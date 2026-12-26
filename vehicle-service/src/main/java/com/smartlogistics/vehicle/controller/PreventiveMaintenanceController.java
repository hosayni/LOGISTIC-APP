package com.smartlogistics.vehicle.controller;

import com.smartlogistics.vehicle.dto.*;
import com.smartlogistics.vehicle.entity.LicenseClass;
import com.smartlogistics.vehicle.service.PreventiveMaintenanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Preventive Maintenance & Eligibility", description = "Odomètre, maintenance préventive, ordres de travail et éligibilité SI")
public class PreventiveMaintenanceController {

    private final PreventiveMaintenanceService preventiveMaintenanceService;

    @PostMapping("/vehicles/{id}/odometer")
    @Operation(summary = "Mettre à jour le kilométrage d'un véhicule (rejette toute régression)")
    public ResponseEntity<VehicleResponse> updateOdometer(
            @PathVariable Long id,
            @Valid @RequestBody OdometerUpdateRequest request
    ) {
        return ResponseEntity.ok(preventiveMaintenanceService.updateOdometer(id, request.newOdometerKm()));
    }

    @GetMapping("/vehicles/eligible")
    @Operation(summary = "Rechercher les véhicules AVAILABLE éligibles selon charge utile SI, permis et capacité")
    public ResponseEntity<List<VehicleResponse>> findEligibleVehicles(
            @RequestParam(required = false) Double minPayloadKg,
            @RequestParam(required = false) LicenseClass licenseClass,
            @RequestParam(required = false) String capability
    ) {
        return ResponseEntity.ok(
                preventiveMaintenanceService.getEligibleVehicles(minPayloadKg, licenseClass, capability)
        );
    }

    @PostMapping("/maintenance-schedules")
    @Operation(summary = "Créer un plan de maintenance préventive pour un véhicule")
    public ResponseEntity<MaintenanceScheduleResponse> createSchedule(
            @Valid @RequestBody MaintenanceScheduleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(preventiveMaintenanceService.createSchedule(request));
    }

    @GetMapping("/work-orders")
    @Operation(summary = "Lister les ordres de travail (optionnellement filtrés par vehicleId)")
    public ResponseEntity<List<WorkOrderResponse>> getWorkOrders(
            @RequestParam(required = false) Long vehicleId
    ) {
        return ResponseEntity.ok(preventiveMaintenanceService.getWorkOrders(vehicleId));
    }
}
