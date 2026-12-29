package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.smartlogistics.tracking.dto.TelemetryRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;

@Service
public class DriverTelemetryAccess {
    private final RestClient drivers;
    private final boolean enabled;

    public DriverTelemetryAccess(@Value("${tracking.driver.assignment-check:false}") boolean enabled,
                                 @Value("${tracking.driver.url:http://localhost:8084}") String url) {
        this.enabled = enabled;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        drivers = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    public void authorize(TelemetryRequest telemetry, String role, String email) {
        if (!enabled || "ADMIN".equals(role)) return;
        if (!"DRIVER".equals(role) || email == null) throw forbidden();
        try {
            Driver driver = drivers.get().uri(builder -> builder.path("/api/drivers/by-email")
                    .queryParam("email", email).build())
                    .header("X-User-Role", "ADMIN")
                    .header("X-User-Email", email)
                    .retrieve().body(Driver.class);
            if (driver == null) throw forbidden();
            Assignment[] assignments = drivers.get().uri("/api/assignments/driver/{id}", driver.id())
                    .header("X-User-Role", "ADMIN")
                    .header("X-User-Id", String.valueOf(driver.id()))
                    .header("X-User-Email", email)
                    .retrieve().body(Assignment[].class);
            if (assignments == null || Arrays.stream(assignments).noneMatch(a -> "ACTIVE".equals(a.status())
                    && telemetry.shipmentId().equals(a.shipmentId()) && telemetry.vehicleId().equals(a.vehicleId()))) {
                throw forbidden();
            }
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound ex) {
            throw forbidden();
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Driver assignment cannot be verified");
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isAssignedToShipment(Long shipmentId, String email) {
        if (!enabled) return true;
        if (shipmentId == null || email == null || email.isBlank()) return false;
        try {
            Driver driver = drivers.get().uri(builder -> builder.path("/api/drivers/by-email")
                    .queryParam("email", email).build())
                    .header("X-User-Role", "ADMIN")
                    .header("X-User-Email", email)
                    .retrieve().body(Driver.class);
            if (driver == null) return false;
            Assignment[] assignments = drivers.get().uri("/api/assignments/driver/{id}", driver.id())
                    .header("X-User-Role", "ADMIN")
                    .header("X-User-Id", String.valueOf(driver.id()))
                    .header("X-User-Email", email)
                    .retrieve().body(Assignment[].class);
            return assignments != null && Arrays.stream(assignments)
                    .anyMatch(a -> shipmentId.equals(a.shipmentId()));
        } catch (RestClientException ex) {
            return false;
        }
    }

    private ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Driver has no active assignment for this shipment and vehicle");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Driver(Long id) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Assignment(Long shipmentId, Long vehicleId, String status) {}
}
