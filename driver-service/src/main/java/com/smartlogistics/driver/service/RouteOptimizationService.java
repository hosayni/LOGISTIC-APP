package com.smartlogistics.driver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.driver.dto.RouteOptimizeRequest;
import com.smartlogistics.driver.dto.RoutePlanResponse;
import com.smartlogistics.driver.dto.RouteStopInput;
import com.smartlogistics.driver.dto.RouteStopResponse;
import com.smartlogistics.driver.entity.RoutePlan;
import com.smartlogistics.driver.entity.RoutePlanStatus;
import com.smartlogistics.driver.entity.RouteStop;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.repository.RoutePlanRepository;
import com.smartlogistics.driver.repository.RouteStopRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RouteOptimizationService {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double AVERAGE_SPEED_KMH = 40.0;
    private static final int STOP_SERVICE_MINUTES = 10;

    private final RoutePlanRepository routePlanRepository;
    private final RouteStopRepository routeStopRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    @Value("${osrm.url:http://osrm:5000}")
    private String osrmUrl = "http://osrm:5000";

    @Transactional
    public RoutePlanResponse optimize(RouteOptimizeRequest request) {
        if (request.stops() == null || request.stops().isEmpty()) {
            throw new BusinessRuleException("Au moins un arrêt est requis pour optimiser une tournée.");
        }

        double totalWeight = request.stops().stream()
                .mapToDouble(s -> s.weightKg() != null ? s.weightKg() : 0.0)
                .sum();
        if (request.maxPayloadKg() != null && totalWeight > request.maxPayloadKg()) {
            throw new BusinessRuleException(
                    "Charge totale (" + totalWeight + " kg) supérieure à la capacité max du véhicule ("
                            + request.maxPayloadKg() + " kg)."
            );
        }

        RoutePlan plan = RoutePlan.builder()
                .planDate(request.planDate() != null ? request.planDate() : LocalDate.now())
                .status(RoutePlanStatus.SOLVING)
                .createdAt(Instant.now())
                .build();
        plan = routePlanRepository.save(plan);

        // Construire la matrice des distances (OSRM si dispo, sinon Haversine)
        List<double[]> coords = new ArrayList<>();
        boolean hasDepot = request.depotLat() != null && request.depotLng() != null;
        if (hasDepot) {
            coords.add(new double[]{request.depotLat(), request.depotLng()});
        } else {
            coords.add(new double[]{request.stops().get(0).lat(), request.stops().get(0).lng()});
        }
        for (RouteStopInput stop : request.stops()) {
            coords.add(new double[]{stop.lat(), stop.lng()});
        }

        String distanceSource = "HAVERSINE";
        double[][] matrix = tryFetchOsrmMatrix(coords);
        if (matrix != null) {
            distanceSource = "OSRM";
        } else {
            matrix = buildHaversineMatrix(coords);
        }

        // Indices des arrêts dans la matrice : 1..n (0 = dépôt)
        List<Integer> optimizedIndices = optimizeIndicesNearestNeighbor2Opt(matrix, request.stops().size());
        double totalDistanceKm = computeTotalDistanceKm(matrix, optimizedIndices);
        int totalDurationMinutes = (int) Math.round((totalDistanceKm / AVERAGE_SPEED_KMH) * 60.0)
                + optimizedIndices.size() * STOP_SERVICE_MINUTES;

        plan.setStatus(RoutePlanStatus.OPTIMIZED);
        plan.setTotalDistanceKm(Math.round(totalDistanceKm * 100.0) / 100.0);
        plan.setTotalDurationMinutes(totalDurationMinutes);
        plan.setDistanceSource(distanceSource);
        plan = routePlanRepository.save(plan);

        List<RouteStop> savedStops = new ArrayList<>();
        Instant cursor = Instant.now();
        int prevNode = 0;
        for (int i = 0; i < optimizedIndices.size(); i++) {
            int stopMatrixIndex = optimizedIndices.get(i);
            RouteStopInput input = request.stops().get(stopMatrixIndex - 1);
            double legKm = matrix[prevNode][stopMatrixIndex];
            long travelMinutes = Math.max(1L, Math.round((legKm / AVERAGE_SPEED_KMH) * 60.0));
            cursor = cursor.plus(Duration.ofMinutes(travelMinutes));

            RouteStop stop = RouteStop.builder()
                    .routePlanId(plan.getId())
                    .driverId(request.driverId())
                    .vehicleId(request.vehicleId())
                    .shipmentId(input.shipmentId())
                    .sequenceOrder(i + 1)
                    .lat(input.lat())
                    .lng(input.lng())
                    .weightKg(input.weightKg())
                    .plannedArrival(cursor)
                    .build();
            savedStops.add(routeStopRepository.save(stop));
            cursor = cursor.plus(Duration.ofMinutes(STOP_SERVICE_MINUTES));
            prevNode = stopMatrixIndex;
        }

        return toResponse(plan, savedStops);
    }

    public RoutePlanResponse getPlanById(Long planId) {
        RoutePlan plan = routePlanRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan de tournée introuvable avec l'id : " + planId));
        List<RouteStop> stops = routeStopRepository.findByRoutePlanIdOrderBySequenceOrderAsc(planId);
        return toResponse(plan, stops);
    }

    public List<Integer> optimizeIndicesNearestNeighbor2Opt(double[][] matrix, int stopCount) {
        List<Integer> route = new ArrayList<>();
        boolean[] visited = new boolean[stopCount + 1];
        int current = 0;
        for (int step = 0; step < stopCount; step++) {
            int bestNext = -1;
            double bestDist = Double.MAX_VALUE;
            for (int node = 1; node <= stopCount; node++) {
                if (!visited[node] && matrix[current][node] < bestDist) {
                    bestDist = matrix[current][node];
                    bestNext = node;
                }
            }
            if (bestNext == -1) {
                break;
            }
            visited[bestNext] = true;
            route.add(bestNext);
            current = bestNext;
        }

        // Amélioration locale 2-Opt
        boolean improved = true;
        while (improved && route.size() > 2) {
            improved = false;
            double currentDist = computeTotalDistanceKm(matrix, route);
            for (int i = 0; i < route.size() - 1; i++) {
                for (int k = i + 1; k < route.size(); k++) {
                    List<Integer> candidate = twoOptSwap(route, i, k);
                    double candidateDist = computeTotalDistanceKm(matrix, candidate);
                    if (candidateDist + 1e-6 < currentDist) {
                        route = candidate;
                        currentDist = candidateDist;
                        improved = true;
                    }
                }
            }
        }
        return route;
    }

    private List<Integer> twoOptSwap(List<Integer> route, int i, int k) {
        List<Integer> result = new ArrayList<>(route.size());
        for (int idx = 0; idx < i; idx++) {
            result.add(route.get(idx));
        }
        for (int idx = k; idx >= i; idx--) {
            result.add(route.get(idx));
        }
        for (int idx = k + 1; idx < route.size(); idx++) {
            result.add(route.get(idx));
        }
        return result;
    }

    public double computeTotalDistanceKm(double[][] matrix, List<Integer> route) {
        if (route == null || route.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        int prev = 0;
        for (int node : route) {
            total += matrix[prev][node];
            prev = node;
        }
        return total;
    }

    public double[][] buildHaversineMatrix(List<double[]> coords) {
        int n = coords.size();
        double[][] matrix = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i == j) {
                    matrix[i][j] = 0.0;
                } else {
                    matrix[i][j] = haversineKm(
                            coords.get(i)[0], coords.get(i)[1],
                            coords.get(j)[0], coords.get(j)[1]
                    );
                }
            }
        }
        return matrix;
    }

    public double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    private double[][] tryFetchOsrmMatrix(List<double[]> coords) {
        try {
            String coordStr = coords.stream()
                    .map(c -> c[1] + "," + c[0]) // OSRM attend lng,lat
                    .collect(Collectors.joining(";"));
            String uri = osrmUrl + "/table/v1/driving/" + coordStr + "?annotations=distance";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(uri))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return null;
            }
            JsonNode root = objectMapper.readTree(resp.body());
            JsonNode distances = root.path("distances");
            if (!distances.isArray() || distances.size() != coords.size()) {
                return null;
            }
            int n = coords.size();
            double[][] matrix = new double[n][n];
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    matrix[i][j] = distances.get(i).get(j).asDouble() / 1000.0; // m -> km
                }
            }
            return matrix;
        } catch (Exception ex) {
            log.debug("OSRM indisponible ({}), fallback automatique sur Haversine", ex.getMessage());
            return null;
        }
    }

    private RoutePlanResponse toResponse(RoutePlan plan, List<RouteStop> stops) {
        List<RouteStopResponse> stopResponses = stops.stream()
                .map(s -> new RouteStopResponse(
                        s.getId(),
                        s.getRoutePlanId(),
                        s.getDriverId(),
                        s.getVehicleId(),
                        s.getShipmentId(),
                        s.getSequenceOrder(),
                        s.getLat(),
                        s.getLng(),
                        s.getWeightKg(),
                        s.getPlannedArrival()
                ))
                .toList();
        return new RoutePlanResponse(
                plan.getId(),
                plan.getPlanDate(),
                plan.getStatus(),
                plan.getTotalDistanceKm(),
                plan.getTotalDurationMinutes(),
                plan.getDistanceSource(),
                plan.getCreatedAt(),
                stopResponses
        );
    }
}
