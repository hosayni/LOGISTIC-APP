package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.service.DispatchService;
import com.smartlogistics.driver.service.HubDirectory;
import com.smartlogistics.driver.service.BatchPlanner;
import com.smartlogistics.driver.entity.Hub;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class DispatchController {
    private final DispatchService dispatch;
    private final HubDirectory hubs;
    private final BatchPlanner planner;

    @PostMapping("/api/route-plans/preview")
    public BatchPlanner.Preview preview(@RequestHeader("X-User-Role") String role,
                                        @RequestBody @Valid BatchPlanner.Input input) {
        admin(role);
        return planner.preview(input);
    }

    public record HubRequest(@NotBlank @Pattern(regexp="[A-Z0-9_-]{1,50}") String code,
                             @NotBlank @Size(max=100) String label,
                             @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
                             @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {}

    @GetMapping("/api/route-plans/hubs")
    public java.util.Collection<Hub> hubs(@RequestHeader("X-User-Role") String role) {
        admin(role);
        return hubs.list();
    }

    @PutMapping("/api/route-plans/hubs")
    public Hub saveHub(@RequestHeader("X-User-Role") String role,
                                                        @Valid @RequestBody HubRequest request) {
        admin(role);
        return hubs.save(new Hub(request.code(), request.label().trim(),
                request.lat(), request.lng()));
    }

    private static void admin(String role) {
        if (!"ADMIN".equals(role)) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN);
    }

    public record Request(@NotNull Long driverId, @NotNull Long vehicleId,
                          @NotEmpty List<@NotNull @Positive Long> shipmentIds,
                          @NotBlank @Size(max=50) String originHub, @Size(max=50) String destinationHub,
                          @Size(max=500) String notes) {}
    public record Result(Long id, double weightKg, double volumeM3, boolean pending) {
        public Result(Long id, double weightKg, double volumeM3) {
            this(id, weightKg, volumeM3, false);
        }
    }

    public record Rescue(@NotNull @Positive Long driverId, @NotNull @Positive Long vehicleId) {}

    @PostMapping("/api/route-plans/{id}/rescue")
    public Result rescue(@PathVariable Long id, @RequestBody @Valid Rescue request,
                         @RequestHeader("X-User-Role") String role) {
        admin(role);
        return dispatch.rescue(id, request);
    }

    @PostMapping("/api/route-plans/dispatch")
    public Result dispatch(@Valid @RequestBody Request request, @RequestHeader("X-User-Role") String role) {
        admin(role);
        return dispatch.create(request);
    }
}
