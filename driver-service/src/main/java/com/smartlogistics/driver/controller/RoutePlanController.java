package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.RouteOptimizeRequest;
import com.smartlogistics.driver.dto.RoutePlanResponse;
import com.smartlogistics.driver.service.RouteOptimizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/route-plans")
@RequiredArgsConstructor
@Tag(name = "Route Plans", description = "Optimisation de tournées multi-arrêts (VRP gratuit : OSRM / fallback Haversine + Nearest-Neighbor / 2-Opt)")
public class RoutePlanController {

    private final RouteOptimizationService routeOptimizationService;

    @PostMapping("/optimize")
    @Operation(summary = "Optimiser une tournée multi-arrêts (retourne 202 Accepted + planId)")
    public ResponseEntity<RoutePlanResponse> optimize(
            @Valid @RequestBody RouteOptimizeRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if ("DRIVER".equals(role) || "CLIENT".equals(role)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Action réservée à l'exploitation");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(routeOptimizationService.optimize(request));
    }

    @GetMapping("/{planId}")
    @Operation(summary = "Consulter un plan de tournée optimisé et la séquence des arrêts")
    public ResponseEntity<RoutePlanResponse> getPlan(@PathVariable Long planId) {
        return ResponseEntity.ok(routeOptimizationService.getPlanById(planId));
    }
}
