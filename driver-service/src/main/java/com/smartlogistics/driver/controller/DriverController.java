package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.AssignmentResponse;
import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.dto.DriverStatusUpdateRequest;
import com.smartlogistics.driver.dto.HosRemainingResponse;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.service.AssignmentService;
import com.smartlogistics.driver.service.DriverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/drivers")
@RequiredArgsConstructor
@Tag(name = "Drivers", description = "Gestion CRUD des chauffeurs, permis, HOS et disponibilité")
public class DriverController {

    private final DriverService driverService;
    private final AssignmentService assignmentService;

    @GetMapping("/me/assignments")
    @Operation(summary = "Lister les missions du chauffeur connecté (via X-User-Id ou ?userId=)")
    public ResponseEntity<List<AssignmentResponse>> findMyAssignments(
            @RequestHeader(value = "X-User-Id", required = false) Long headerUserId,
            @RequestParam(value = "userId", required = false) Long paramUserId
    ) {
        Long effectiveUserId = headerUserId != null ? headerUserId : paramUserId;
        if (effectiveUserId == null) {
            throw new BusinessRuleException("Identifiant utilisateur requis (header X-User-Id ou paramètre userId)");
        }
        return ResponseEntity.ok(assignmentService.getAssignmentsByUserId(effectiveUserId));
    }

    @PostMapping
    @Operation(summary = "Créer un chauffeur")
    public ResponseEntity<DriverResponse> create(@Valid @RequestBody DriverRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(driverService.createDriver(request));
    }

    @GetMapping
    @Operation(summary = "Lister tous les chauffeurs")
    public ResponseEntity<List<DriverResponse>> findAll() {
        return ResponseEntity.ok(driverService.getAllDrivers());
    }

    @GetMapping("/available")
    @Operation(summary = "Lister les chauffeurs disponibles (AVAILABLE)")
    public ResponseEntity<List<DriverResponse>> findAvailable() {
        return ResponseEntity.ok(driverService.getAvailableDrivers());
    }

    @GetMapping("/by-email")
    @Operation(summary = "Rechercher un chauffeur par email")
    public ResponseEntity<DriverResponse> findByEmail(@RequestParam String email) {
        return ResponseEntity.ok(driverService.getDriverByEmail(email));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un chauffeur par identifiant")
    public ResponseEntity<DriverResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(driverService.getDriverById(id));
    }

    @GetMapping("/{id}/hos-remaining")
    @Operation(summary = "Consulter le temps de conduite journalier restant (HOS)")
    public ResponseEntity<HosRemainingResponse> getHosRemaining(@PathVariable Long id) {
        return ResponseEntity.ok(driverService.getHosRemaining(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour les informations d'un chauffeur")
    public ResponseEntity<DriverResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody DriverRequest request
    ) {
        return ResponseEntity.ok(driverService.updateDriver(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Mettre à jour le statut de disponibilité d'un chauffeur")
    public ResponseEntity<DriverResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody DriverStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(driverService.updateDriverStatus(id, request.status()));
    }
}
