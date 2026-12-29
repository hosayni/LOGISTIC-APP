package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.service.DispatchService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class DispatchController {
    private final DispatchService dispatch;
    public record Request(@NotNull Long driverId, @NotNull Long vehicleId,
                          @NotEmpty List<@NotNull @Positive Long> shipmentIds,
                          @NotBlank @Size(max=50) String originHub, @Size(max=50) String destinationHub,
                          @Size(max=500) String notes) {}
    public record Result(Long id, double weightKg, double volumeM3) {}

    public record Rescue(@NotNull @Positive Long driverId, @NotNull @Positive Long vehicleId) {}

    @PostMapping("/api/route-plans/{id}/rescue")
    public Result rescue(@PathVariable Long id, @RequestBody @Valid Rescue request,
                         @RequestHeader("X-User-Role") String role) {
        if (!"ADMIN".equals(role)) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN);
        return dispatch.rescue(id, request);
    }

    @PostMapping("/api/route-plans/dispatch")
    public Result dispatch(
            @Valid @RequestBody Request request,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if ("DRIVER".equals(role) || "CLIENT".equals(role)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Action réservée à l'exploitation");
        }
        return dispatch.create(request);
    }
}
