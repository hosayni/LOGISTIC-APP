package com.smartlogistics.tracking.controller;

import com.smartlogistics.tracking.entity.GpsPosition;
import com.smartlogistics.tracking.repository.GpsPositionRepository;
import com.smartlogistics.tracking.service.TrackingService;
import com.smartlogistics.tracking.service.TrackingStreamService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.time.Instant;
import java.util.List;
import java.util.Collections;

@RestController
@RequestMapping("/api/tracking/shipment/{shipmentId}")
@RequiredArgsConstructor
public class GpsHistoryController {
    private final TrackingService tracking;
    private final GpsPositionRepository positions;
    private final TrackingStreamService streams;

    @GetMapping("/gps")
    public List<GpsPosition> history(@PathVariable Long shipmentId, @RequestAttribute("userRole") String role,
                                     @RequestParam(defaultValue = "500") int limit) {
        requireAdmin(role);
        tracking.getSummary(shipmentId);
        var result = new java.util.ArrayList<>(positions.findByShipmentIdOrderByRecordedAtDesc(shipmentId, PageRequest.of(0, Math.max(1, Math.min(2000, limit)))));
        Collections.reverse(result);
        return result;
    }

    @GetMapping(value = "/gps/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(@PathVariable Long shipmentId, @RequestAttribute("userRole") String role) {
        requireAdmin(role);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Accel-Buffering", "no")
                .body(streams.subscribe(() -> snapshot(shipmentId)));
    }

    private Snapshot snapshot(Long id) {
        var summary = tracking.getSummary(id);
        return new Snapshot(summary.getCurrentStatus().name(), summary.getVehicleId(), summary.getLatitude(), summary.getLongitude(),
                summary.getSpeedKmh(), summary.getPositionRecordedAt(), summary.getEstimatedArrival(), summary.getEtaSource(),
                summary.getLastGeofence(), summary.getGeofenceInside(), summary.isDelayed());
    }

    private void requireAdmin(String role) {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public record Snapshot(String status, Long vehicleId, Double latitude, Double longitude, Double speedKmh,
                           Instant positionRecordedAt, Instant estimatedArrival, String etaSource,
                           String lastGeofence, Boolean geofenceInside, boolean delayed) {}
}
