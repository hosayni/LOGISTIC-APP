package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.DriverShiftResponse;
import com.smartlogistics.driver.dto.DutyStatusUpdateRequest;
import com.smartlogistics.driver.service.DriverShiftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/drivers/{driverId}/shifts")
@RequiredArgsConstructor
@Tag(name = "Driver Shifts", description = "Gestion des prises de service (clock-in / clock-out) et statuts HOS")
public class DriverShiftController {

    private final DriverShiftService driverShiftService;

    @PostMapping("/clock-in")
    @Operation(summary = "Démarrer un shift de travail pour un chauffeur")
    public ResponseEntity<DriverShiftResponse> clockIn(@PathVariable Long driverId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(driverShiftService.clockIn(driverId));
    }

    @PatchMapping("/status")
    @Operation(summary = "Changer le statut de service actif (DRIVING, BREAK, ON_DUTY, OFF_DUTY)")
    public ResponseEntity<DriverShiftResponse> updateStatus(
            @PathVariable Long driverId,
            @Valid @RequestBody DutyStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(driverShiftService.updateDutyStatus(driverId, request.dutyStatus()));
    }

    @PostMapping("/clock-out")
    @Operation(summary = "Terminer le shift actif d'un chauffeur")
    public ResponseEntity<DriverShiftResponse> clockOut(@PathVariable Long driverId) {
        return ResponseEntity.ok(driverShiftService.clockOut(driverId));
    }

    @GetMapping
    @Operation(summary = "Consulter l'historique des shifts et journaux HOS d'un chauffeur")
    public ResponseEntity<List<DriverShiftResponse>> getShifts(@PathVariable Long driverId) {
        return ResponseEntity.ok(driverShiftService.getShiftsByDriver(driverId));
    }
}
