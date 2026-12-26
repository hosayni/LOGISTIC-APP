package com.smartlogistics.tracking.controller;

import com.smartlogistics.tracking.entity.GeofenceZone;
import com.smartlogistics.tracking.repository.GeofenceZoneRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/tracking/geofences")
@RequiredArgsConstructor
public class GeofenceController {
    private final GeofenceZoneRepository zones;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GeofenceZone create(@Valid @RequestBody GeofenceZone zone, @RequestAttribute("userRole") String role) {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (zone.getKind() == GeofenceZone.Kind.DESTINATION && zone.getShipmentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Destination requires shipmentId");
        }
        zone.setId(null);
        return zones.save(zone);
    }

    @GetMapping
    public List<GeofenceZone> list(@RequestAttribute("userRole") String role) {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return zones.findAll();
    }
}
