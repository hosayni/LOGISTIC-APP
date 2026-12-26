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

    @PostMapping("/telemetry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void publish(@Valid @RequestBody TelemetryRequest request) {
        telemetry.publish(request);
    }
}
