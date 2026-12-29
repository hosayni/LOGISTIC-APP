package com.smartlogistics.vehicle.controller;

import com.smartlogistics.vehicle.dto.*;
import com.smartlogistics.vehicle.service.VehicleAnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
@Tag(name = "Vehicle DVIR & Fuel TCO", description = "Inspections sécurité DVIR, suivi carburant et calcul TCO")
public class VehicleAnalyticsController {

    private final VehicleAnalyticsService vehicleAnalyticsService;

    @PostMapping("/{id}/inspections")
    @Operation(summary = "Soumettre une inspection DVIR (un défaut CRITICAL bascule le véhicule en MAINTENANCE)")
    public ResponseEntity<InspectionReportResponse> submitInspection(
            @PathVariable Long id,
            @Valid @RequestBody InspectionReportRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vehicleAnalyticsService.submitInspection(id, request));
    }

    @GetMapping("/{id}/inspections")
    @Operation(summary = "Lister les rapports d'inspection DVIR d'un véhicule")
    public ResponseEntity<List<InspectionReportResponse>> getInspections(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleAnalyticsService.getInspections(id));
    }

    @PatchMapping("/{id}/defects/{defectId}/resolve")
    @Operation(summary = "Marquer un défaut d'inspection DVIR comme résolu")
    public ResponseEntity<InspectionDefectResponse> resolveDefect(
            @PathVariable Long id,
            @PathVariable Long defectId
    ) {
        return ResponseEntity.ok(vehicleAnalyticsService.resolveDefect(id, defectId));
    }

    @PostMapping("/{id}/fuel-logs")
    @Operation(summary = "Enregistrer un plein de carburant pour un véhicule")
    public ResponseEntity<FuelLogResponse> addFuelLog(
            @PathVariable Long id,
            @Valid @RequestBody FuelLogRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vehicleAnalyticsService.addFuelLog(id, request));
    }

    @GetMapping("/{id}/fuel-logs")
    @Operation(summary = "Lister les pleins de carburant d'un véhicule")
    public ResponseEntity<List<FuelLogResponse>> getFuelLogs(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleAnalyticsService.getFuelLogs(id));
    }

    @GetMapping("/{id}/tco")
    @Operation(summary = "Calculer le TCO (coût carburant + maintenance, coût/km, L/100km entre pleins complets)")
    public ResponseEntity<VehicleTcoResponse> getTco(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ResponseEntity.ok(vehicleAnalyticsService.calculateTco(id, from, to));
    }
}
