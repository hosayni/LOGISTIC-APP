package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.RouteOptimizeRequest;
import com.smartlogistics.driver.dto.RoutePlanResponse;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.RoutePlan;
import com.smartlogistics.driver.repository.DriverRepository;
import com.smartlogistics.driver.repository.RoutePlanRepository;
import com.smartlogistics.driver.service.RouteOptimizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/route-plans")
@RequiredArgsConstructor
@Tag(name = "Route Plans", description = "Optimisation de tournées multi-arrêts (VRP gratuit : OSRM / fallback Haversine + Nearest-Neighbor / 2-Opt)")
public class RoutePlanController {

    private final RouteOptimizationService routeOptimizationService;
    private final RoutePlanRepository routePlanRepository;
    private final DriverRepository driverRepository;

    @PostMapping("/optimize")
    @Operation(summary = "Optimiser une tournée multi-arrêts (retourne 202 Accepted + planId)")
    public ResponseEntity<RoutePlanResponse> optimize(
            @Valid @RequestBody RouteOptimizeRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if ("DRIVER".equals(role) || "CLIENT".equals(role)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Action réservée à l'exploitation");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(routeOptimizationService.optimize(request));
    }

    @GetMapping("/{planId}")
    @Operation(summary = "Consulter un plan de tournée optimisé et la séquence des arrêts")
    public ResponseEntity<RoutePlanResponse> getPlan(
            @PathVariable Long planId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        if ("CLIENT".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
        }
        if ("DRIVER".equals(role)) {
            if (userId == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            Driver driver = driverRepository.findByUserId(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Profil chauffeur introuvable"));
            RoutePlan plan = routePlanRepository.findById(planId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan de tournée introuvable"));
            if (plan.getDriverId() == null || !plan.getDriverId().equals(driver.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à la tournée d'un autre chauffeur");
            }
        }
        return ResponseEntity.ok(routeOptimizationService.getPlanById(planId));
    }
}
