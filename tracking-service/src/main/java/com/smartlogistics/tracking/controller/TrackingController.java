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

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    public TrackingEvent createEvent(
            @Valid @RequestBody TrackingEventRequest request) {
        return trackingService.createEvent(request);
    }

    @GetMapping("/shipment/{shipmentId}")
    public List<TrackingEvent> getHistory(
            @PathVariable Long shipmentId) {
        return trackingService.getHistory(shipmentId);
    }

    @GetMapping("/code/{trackingCode}")
    public List<TrackingEvent> getHistoryByCode(
            @PathVariable String trackingCode) {
        return trackingService.getHistoryByCode(trackingCode);
    }

    @GetMapping("/shipment/{shipmentId}/summary")
    public ShipmentTrackingSummary getSummary(
            @PathVariable Long shipmentId) {
        return trackingService.getSummary(shipmentId);
    }

    @GetMapping("/code/{trackingCode}/summary")
    public ShipmentTrackingSummary getSummaryByCode(
            @PathVariable String trackingCode) {
        integration.reconcile(trackingCode);
        return trackingService.getSummaryByCode(trackingCode);
    }

    @GetMapping("/delays")
    public List<DelayAlert> getDelays() {
        return trackingService.getDelays();
    }
}
