package com.smartlogistics.tracking.controller;

import com.smartlogistics.tracking.dto.TelemetryRequest;
import com.smartlogistics.tracking.service.TelemetryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tracking")
@RequiredArgsConstructor
public class TelemetryController {
    private final TelemetryService telemetry;
    private final com.smartlogistics.tracking.service.DriverTelemetryAccess access;
    private final com.smartlogistics.tracking.repository.TrackingDemoRunRepository demoRuns;

    @PostMapping("/telemetry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void publish(@Valid @RequestBody TelemetryRequest request,
                        @RequestAttribute("userRole") String role,
                        @RequestAttribute("userEmail") String email) {
        demoRuns.findById(request.shipmentId()).ifPresent(run -> {
            if (!"ADMIN".equals(role) || !run.getVehicleId().equals(request.vehicleId())) {
                throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Demo vehicle mismatch");
            }
        });
        access.authorize(request, role, email);
        telemetry.publish(request);
    }
}
