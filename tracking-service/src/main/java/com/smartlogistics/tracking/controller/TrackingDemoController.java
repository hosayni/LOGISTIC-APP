package com.smartlogistics.tracking.controller;

import com.smartlogistics.tracking.dto.TrackingEventRequest;
import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.*;
import com.smartlogistics.tracking.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@RestController
@RequestMapping("/api/tracking/demo")
@ConditionalOnProperty(name = "tracking.demo.enabled", havingValue = "true")
@RequiredArgsConstructor
public class TrackingDemoController {
    private final TrackingService tracking;
    private final ShipmentTrackingSummaryRepository summaries;
    private final GeofenceZoneRepository zones;
    private final DemoRouteService routes;
    private final TrackingDemoRunRepository runs;
    private final com.fasterxml.jackson.databind.ObjectMapper mapper;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Demo create(@RequestAttribute("userRole") String role, @RequestParam(defaultValue = "false") boolean late, @RequestParam(defaultValue = "1") long vehicleId) throws com.fasterxml.jackson.core.JsonProcessingException {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (vehicleId < 1 || vehicleId > 1_000_000_000L) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid demo vehicle" );
        var route = routes.route();
        long id;
        do { id = ThreadLocalRandom.current().nextLong(8_000_000_000_000L, 9_000_000_000_000L); }
        while (summaries.existsById(id));
        String code = "DEMO-V3-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        tracking.createEvent(TrackingEventRequest.builder().shipmentId(id).trackingCode(code).status(TrackingStatus.IN_TRANSIT)
                .location("Casablanca").comment("Expédition fictive Tracking V3").estimatedDelivery(Instant.now().plusSeconds(late ? -60 : 7200)).build());
        var start = zone(id, "Départ Casablanca", GeofenceZone.Kind.WAREHOUSE, route.points().get(0));
        var end = zone(id, "Arrivée Rabat", GeofenceZone.Kind.DESTINATION, route.points().get(route.points().size() - 1));
        runs.save(TrackingDemoRun.builder().shipmentId(id).vehicleId(vehicleId).createdAt(Instant.now()).routeJson(mapper.writeValueAsString(route)).build());
        return new Demo(id, code, vehicleId, route, List.of(start, end));
    }

    private GeofenceZone zone(long id, String name, GeofenceZone.Kind kind, List<Double> point) {
        var zone = new GeofenceZone();
        zone.setShipmentId(id); zone.setName(name); zone.setKind(kind);
        zone.setLatitude(point.get(0)); zone.setLongitude(point.get(1)); zone.setRadiusMeters(1000.0);
        return zones.save(zone);
    }

    @GetMapping
    public List<Overview> list(@RequestAttribute("userRole") String role) {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return runs.findTop50ByOrderByCreatedAtDesc().stream().map(run -> new Overview(run.getVehicleId(), tracking.getSummary(run.getShipmentId()))).toList();
    }

    @GetMapping("/{id}")
    public Demo get(@PathVariable long id, @RequestAttribute("userRole") String role) throws com.fasterxml.jackson.core.JsonProcessingException {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var run = runs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var summary = tracking.getSummary(id);
        return new Demo(id, summary.getTrackingCode(), run.getVehicleId(), mapper.readValue(run.getRouteJson(), DemoRouteService.Route.class),
                zones.findByShipmentIdOrShipmentIdIsNull(id).stream().filter(zone -> Long.valueOf(id).equals(zone.getShipmentId())).toList());
    }

    public record Demo(long shipmentId, String trackingCode, long vehicleId, DemoRouteService.Route route, List<GeofenceZone> zones) {}
    public record Overview(long vehicleId, ShipmentTrackingSummary summary) {}
}
