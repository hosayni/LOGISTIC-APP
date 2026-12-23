package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.AssignmentRequest;
import com.smartlogistics.driver.dto.AssignmentResponse;
import com.smartlogistics.driver.service.AssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/assignments")
@RequiredArgsConstructor
@Tag(name = "Assignments", description = "Affectation résiliente chauffeur + véhicule + expédition")
public class AssignmentController {

    private final AssignmentService assignmentService;

    @PostMapping
    @Operation(summary = "Créer une affectation (vérifie disponibilité chauffeur et véhicule puis met à jour les statuts)")
    public ResponseEntity<AssignmentResponse> create(@Valid @RequestBody AssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assignmentService.createAssignment(request));
    }

    @GetMapping
    @Operation(summary = "Lister toutes les affectations")
    public ResponseEntity<List<AssignmentResponse>> findAll() {
        return ResponseEntity.ok(assignmentService.getAllAssignments());
    }

    @GetMapping("/driver/{driverId}")
    @Operation(summary = "Lister les affectations d'un chauffeur")
    public ResponseEntity<List<AssignmentResponse>> findByDriver(@PathVariable Long driverId) {
        return ResponseEntity.ok(assignmentService.getAssignmentsByDriver(driverId));
    }

    @PatchMapping("/{id}/complete")
    @Operation(summary = "Clôturer une affectation et libérer automatiquement le chauffeur et le véhicule")
    public ResponseEntity<AssignmentResponse> complete(@PathVariable Long id) {
        return ResponseEntity.ok(assignmentService.completeAssignment(id));
    }
}
