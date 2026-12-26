package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.dto.TelemetryRequest;
import com.smartlogistics.tracking.entity.GeofenceZone;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

@Service
public class DynamicEtaService {
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public DynamicEtaService(ObjectMapper mapper, @Value("${tracking.osrm.url:https://router.project-osrm.org}") String baseUrl) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
    }

    public Estimate estimate(TelemetryRequest position, GeofenceZone destination) {
        double distance = GeoDistance.meters(position.lat(), position.lng(), destination.getLatitude(), destination.getLongitude());
        long seconds = Math.round(distance / (40000.0 / 3600));
        String source = "HAVERSINE";
        try {
            if (!baseUrl.isBlank()) {
                URI uri = URI.create(baseUrl + "/route/v1/driving/" + position.lng() + "," + position.lat()
                        + ";" + destination.getLongitude() + "," + destination.getLatitude() + "?overview=false");
                var response = client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                var duration = mapper.readTree(response.body()).path("routes").path(0).path("duration");
                if (response.statusCode() == 200 && duration.isNumber() && duration.asDouble() >= 0) {
                    seconds = Math.round(duration.asDouble());
                    source = "OSRM";
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            // Distance-based estimate is available even when routing is unavailable.
        }
        return new Estimate(position.recordedAt().plusSeconds(seconds), source);
    }

    public record Estimate(Instant arrival, String source) {}
}
