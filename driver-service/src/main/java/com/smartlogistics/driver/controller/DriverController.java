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
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/drivers")
@RequiredArgsConstructor
@Tag(name = "Drivers", description = "Gestion CRUD des chauffeurs, permis, HOS et disponibilité")
public class DriverController {

    private final DriverService driverService;
    private final AssignmentService assignmentService;

    @GetMapping("/internal/by-user/{userId}")
    @Operation(summary = "Endpoint interne : récupérer l'identifiant chauffeur à partir de son userId")
    public ResponseEntity<Long> findInternalDriverIdByUserId(@PathVariable Long userId) {
        return ResponseEntity.ok(driverService.getDriverByUserId(userId).id());
    }

    @GetMapping("/me/assignments")
    @Operation(summary = "Lister les missions du chauffeur connecté (via X-User-Id)")
    public ResponseEntity<List<AssignmentResponse>> findMyAssignments(
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long headerUserId,
            @RequestParam(value = "userId", required = false) Long paramUserId
    ) {
        Long effectiveUserId;
        if ("DRIVER".equals(userRole)) {
            if (headerUserId == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            effectiveUserId = headerUserId;
        } else {
            effectiveUserId = headerUserId != null ? headerUserId : paramUserId;
        }
        if (effectiveUserId == null) {
            throw new BusinessRuleException("Identifiant utilisateur requis (header X-User-Id ou paramètre userId)");
        }
        return ResponseEntity.ok(assignmentService.getAssignmentsByUserId(effectiveUserId));
    }

    @PostMapping
    @Operation(summary = "Créer un chauffeur")
    public ResponseEntity<DriverResponse> create(
            @Valid @RequestBody DriverRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(driverService.createDriver(request));
    }

    @GetMapping
    @Operation(summary = "Lister tous les chauffeurs")
    public ResponseEntity<List<DriverResponse>> findAll(
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        List<DriverResponse> all = driverService.getAllDrivers();
        if ("DRIVER".equals(userRole)) {
            return ResponseEntity.ok(all.stream()
                    .filter(d -> isSelf(d, userId, userEmail))
                    .toList());
        }
        return ResponseEntity.ok(all);
    }

    @GetMapping("/available")
    @Operation(summary = "Lister les chauffeurs disponibles (AVAILABLE)")
    public ResponseEntity<List<DriverResponse>> findAvailable(
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        return ResponseEntity.ok(driverService.getAvailableDrivers());
    }

    @GetMapping("/by-email")
    @Operation(summary = "Rechercher un chauffeur par email")
    public ResponseEntity<DriverResponse> findByEmail(
            @RequestParam String email,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("DRIVER".equals(userRole) && (userEmail == null || !userEmail.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit au profil d'un autre chauffeur");
        }
        return ResponseEntity.ok(driverService.getDriverByEmail(email));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un chauffeur par identifiant")
    public ResponseEntity<DriverResponse> findById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        DriverResponse driver = driverService.getDriverById(id);
        assertDriverAccess(driver, userRole, userId, userEmail);
        return ResponseEntity.ok(driver);
    }

    @GetMapping("/{id}/hos-remaining")
    @Operation(summary = "Consulter le temps de conduite journalier restant (HOS)")
    public ResponseEntity<HosRemainingResponse> getHosRemaining(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("DRIVER".equals(userRole)) {
            assertDriverAccess(driverService.getDriverById(id), userRole, userId, userEmail);
        }
        return ResponseEntity.ok(driverService.getHosRemaining(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour les informations d'un chauffeur")
    public ResponseEntity<DriverResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody DriverRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        return ResponseEntity.ok(driverService.updateDriver(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Mettre à jour le statut de disponibilité d'un chauffeur")
    public ResponseEntity<DriverResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody DriverStatusUpdateRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("DRIVER".equals(userRole)) {
            assertDriverAccess(driverService.getDriverById(id), userRole, userId, userEmail);
        }
        return ResponseEntity.ok(driverService.updateDriverStatus(id, request.status()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un chauffeur (refusé si en mission active)")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if (userRole != null && !"ADMIN".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        driverService.deleteDriver(id);
        return ResponseEntity.noContent().build();
    }

    private void assertDriverAccess(DriverResponse driver, String userRole, Long userId, String userEmail) {
        if ("DRIVER".equals(userRole) && !isSelf(driver, userId, userEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit aux données d'un autre chauffeur");
        }
    }

    private boolean isSelf(DriverResponse driver, Long userId, String userEmail) {
        if (userId != null && userId.equals(driver.userId())) {
            return true;
        }
        return userEmail != null && driver.email() != null && userEmail.equalsIgnoreCase(driver.email());
    }
}
