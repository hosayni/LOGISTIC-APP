package com.smartlogistics.tracking.controller;

import com.smartlogistics.tracking.dto.TrackingEventRequest;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.service.TrackingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tracking")
@RequiredArgsConstructor
public class TrackingController {

    private final TrackingService trackingService;
    private final com.smartlogistics.tracking.service.ShipmentIntegrationService integration;
    private final com.smartlogistics.tracking.service.DriverTelemetryAccess driverAccess;

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    public TrackingEvent createEvent(
            @Valid @RequestBody TrackingEventRequest request) {
        return trackingService.createEvent(request);
    }

    @GetMapping("/shipment/{shipmentId}")
    public List<TrackingEvent> getHistory(
            @PathVariable Long shipmentId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        authorizeShipmentAccess(shipmentId, role, clientId, email);
        return trackingService.getHistory(shipmentId);
    }

    @GetMapping("/code/{trackingCode}")
    public List<TrackingEvent> getHistoryByCode(
            @PathVariable String trackingCode,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        ShipmentTrackingSummary summary = trackingService.getSummaryByCode(trackingCode);
        authorizeShipmentAccess(summary.getShipmentId(), role, clientId, email);
        return trackingService.getHistoryByCode(trackingCode);
    }

    @GetMapping("/shipment/{shipmentId}/summary")
    public ShipmentTrackingSummary getSummary(
            @PathVariable Long shipmentId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        authorizeShipmentAccess(shipmentId, role, clientId, email);
        return trackingService.getSummary(shipmentId);
    }

    @GetMapping("/summaries")
    public List<ShipmentTrackingSummary> getSummaries(
            @RequestParam(name = "shipmentIds", required = false) List<Long> shipmentIds,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        if (shipmentIds == null || shipmentIds.isEmpty()) {
            return List.of();
        }
        List<Long> allowedIds = shipmentIds.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .limit(50)
                .filter(id -> {
                    try {
                        authorizeShipmentAccess(id, role, clientId, email);
                        return true;
                    } catch (org.springframework.web.server.ResponseStatusException ex) {
                        return false;
                    }
                })
                .toList();
        return trackingService.getSummaries(allowedIds);
    }

    @GetMapping("/code/{trackingCode}/summary")
    public ShipmentTrackingSummary getSummaryByCode(
            @PathVariable String trackingCode,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long clientId,
            @RequestHeader(value = "X-User-Email", required = false) String email) {
        integration.reconcile(trackingCode);
        ShipmentTrackingSummary summary = trackingService.getSummaryByCode(trackingCode);
        authorizeShipmentAccess(summary.getShipmentId(), role, clientId, email);
        return summary;
    }

    private void authorizeShipmentAccess(Long shipmentId, String role, Long clientId, String email) {
        if ("CLIENT".equals(role) && integration.isEnabled()) {
            if (clientId == null) {
                throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Profil client absent");
            }
            Long ownerClientId = integration.findOwnerClientId(shipmentId)
                    .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à ce suivi"));
            if (!clientId.equals(ownerClientId)) {
                throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à ce suivi");
            }
        } else if ("DRIVER".equals(role) && driverAccess.isEnabled()) {
            if (!driverAccess.isAssignedToShipment(shipmentId, email)) {
                throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à ce suivi");
            }
        }
    }

    @GetMapping("/delays")
    public List<DelayAlert> getDelays() {
        return trackingService.getDelays();
    }
}
