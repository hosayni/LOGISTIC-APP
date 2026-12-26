package com.smartlogistics.tracking.controller;

import com.smartlogistics.tracking.service.PublicTrackingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/tracking")
@RequiredArgsConstructor
public class PublicTrackingController {
    private final PublicTrackingService tracking;
    private final com.smartlogistics.tracking.service.TrackingStreamService streams;

    @GetMapping(value = "/public/{token}/stream", produces = "text/event-stream")
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.SseEmitter> stream(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Accel-Buffering", "no").body(streams.subscribe(() -> tracking.view(token)));
    }

    @PostMapping("/shipment/{shipmentId}/public-token")
    public ResponseEntity<Map<String, String>> issue(@PathVariable Long shipmentId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("token", tracking.issue(shipmentId)));
    }

    @GetMapping("/public/{token}")
    public ResponseEntity<PublicTrackingService.PublicView> get(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(tracking.view(token));
    }
}
