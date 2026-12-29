package com.smartlogistics.vehicle.controller;

import com.smartlogistics.vehicle.dto.MaintenanceLogRequest;
import com.smartlogistics.vehicle.dto.MaintenanceLogResponse;
import com.smartlogistics.vehicle.dto.VehicleRequest;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.dto.VehicleStatusUpdateRequest;
import com.smartlogistics.vehicle.service.VehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
@Tag(name = "Vehicles", description = "Gestion de la flotte de véhicules, disponibilité et maintenance")
public class VehicleController {

    private final VehicleService vehicleService;

    @PostMapping
    @Operation(summary = "Enregistrer un nouveau véhicule")
    public ResponseEntity<VehicleResponse> create(
            @Valid @RequestBody VehicleRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        requireAdminIfHeaderPresent(role);
        return ResponseEntity.status(HttpStatus.CREATED).body(vehicleService.createVehicle(request));
    }

    @GetMapping
    @Operation(summary = "Lister tous les véhicules de la flotte")
    public ResponseEntity<List<VehicleResponse>> findAll() {
        return ResponseEntity.ok(vehicleService.getAllVehicles());
    }

    @GetMapping("/available")
    @Operation(summary = "Lister uniquement les véhicules AVAILABLE compatibles avec le poids et volume minimum")
    public ResponseEntity<List<VehicleResponse>> findAvailable(
            @RequestParam(required = false) Double minWeight,
            @RequestParam(required = false) Double minVolume
    ) {
        return ResponseEntity.ok(vehicleService.getAvailableVehicles(minWeight, minVolume));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un véhicule par identifiant")
    public ResponseEntity<VehicleResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.getVehicleById(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour les informations d'un véhicule")
    public ResponseEntity<VehicleResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody VehicleRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        requireAdminIfHeaderPresent(role);
        return ResponseEntity.ok(vehicleService.updateVehicle(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Mettre à jour le statut d'un véhicule (AVAILABLE, IN_USE, MAINTENANCE)")
    public ResponseEntity<VehicleResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody VehicleStatusUpdateRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        requireAdminIfHeaderPresent(role);
        return ResponseEntity.ok(vehicleService.updateVehicleStatus(id, request.status()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un véhicule de la flotte (refusé si IN_USE)")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        requireAdminIfHeaderPresent(role);
        vehicleService.deleteVehicle(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/maintenance")
    @Operation(summary = "Ajouter une intervention de maintenance (bascule le véhicule en MAINTENANCE)")
    public ResponseEntity<MaintenanceLogResponse> addMaintenance(
            @PathVariable Long id,
            @Valid @RequestBody MaintenanceLogRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role
    ) {
        requireAdminIfHeaderPresent(role);
        return ResponseEntity.status(HttpStatus.CREATED).body(vehicleService.addMaintenanceLog(id, request));
    }

    @GetMapping("/{id}/maintenance")
    @Operation(summary = "Consulter l'historique de maintenance d'un véhicule")
    public ResponseEntity<List<MaintenanceLogResponse>> getMaintenance(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleService.getMaintenanceLogs(id));
    }

    private void requireAdminIfHeaderPresent(String role) {
        if (role != null && !"ADMIN".equals(role)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Droits administrateur requis pour modifier la flotte");
        }
    }
}
