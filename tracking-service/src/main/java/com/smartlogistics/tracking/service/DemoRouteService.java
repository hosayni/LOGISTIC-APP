package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Service
public class DemoRouteService {
    private static final List<List<Double>> FALLBACK = List.of(
            List.of(33.5731, -7.5898), List.of(33.590, -7.548), List.of(33.650, -7.445),
            List.of(33.702, -7.385), List.of(33.759, -7.270), List.of(33.838, -7.140),
            List.of(33.910, -6.981), List.of(33.961, -6.891), List.of(34.0209, -6.8416));
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    public DemoRouteService(ObjectMapper mapper, @Value("${tracking.osrm.url:https://router.project-osrm.org}") String baseUrl) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
    }

    public Route route() {
        try {
            if (!baseUrl.isBlank()) {
                var uri = URI.create(baseUrl + "/route/v1/driving/-7.5898,33.5731;-6.8416,34.0209?overview=full&geometries=geojson");
                var response = client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8)).GET().build(), HttpResponse.BodyHandlers.ofString());
                var body = mapper.readTree(response.body());
                var geometry = body.path("routes").path(0).path("geometry").path("coordinates");
                if (response.statusCode() == 200 && "Ok".equals(body.path("code").asText()) && geometry.isArray() && geometry.size() >= 2) {
                    List<List<Double>> points = new ArrayList<>();
                    for (var coordinate : geometry) points.add(List.of(coordinate.get(1).asDouble(), coordinate.get(0).asDouble()));
                    return new Route("OSRM", points);
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            // The labelled approximation is available when routing is offline.
        }
        return new Route("FALLBACK", FALLBACK);
    }

    public record Route(String source, List<List<Double>> points) {}
}
