package com.smartlogistics.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

@EmbeddedKafka(partitions = 1, kraft = true, bootstrapServersProperty = "spring.kafka.bootstrap-servers",
        topics = {"tracking-events", "tracking-aggregated", "tracking-delayed-summaries",
                "tracking.vehicle.telemetry.v1", "tracking.geofence.entered.v1",
                "tracking.geofence.exited.v1", "tracking.eta.updated.v1"})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:trackinglive;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.streams.application-id=tracking-live-integration",
        "spring.kafka.streams.properties.commit.interval.ms=100",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.cloud.config.enabled=false", "eureka.client.enabled=false",
        "tracking.shipment.sync.enabled=false", "tracking.osrm.url=", "tracking.demo.enabled=true",
        "management.health.rabbit.enabled=false"
})
@DirtiesContext
class TrackingBackendIntegrationTest {
    private static final javax.crypto.SecretKey KEY = Jwts.SIG.HS256.key().build();
    @Autowired TestRestTemplate rest;
    @Autowired StreamsBuilderFactoryBean streams;
    @Autowired ObjectMapper mapper;
    @LocalServerPort int port;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        String stateDir = Files.createTempDirectory("tracking-backend-kafka-").toString();
        registry.add("spring.kafka.streams.properties.state.dir", () -> stateDir);
        registry.add("app.jwt.secret", () -> Encoders.BASE64.encode(KEY.getEncoded()));
    }

    @Test
    void gpsGeofencingEtaSseDelayAndDeliveryWorkThroughRealKafka() throws Exception {
        final long id = 991L;
        final String code = "SL-BACKEND-IT";
        String jwt = token("ADMIN");
        await(() -> streams.getKafkaStreams() != null
                && streams.getKafkaStreams().state() == org.apache.kafka.streams.KafkaStreams.State.RUNNING);
        assertEquals("UP", get("/actuator/health", null, 200).path("status").asText());

        // Fractional nanoseconds round up at database precision. The event and stored watermark must match.
        Instant eventTime = Instant.now().minusSeconds(90).truncatedTo(ChronoUnit.SECONDS).plusNanos(999999900);
        Instant promise = eventTime.minusSeconds(60);
        post("/api/tracking/events", Map.of("shipmentId", id, "trackingCode", code,
                "status", "IN_TRANSIT", "location", "Private integration address",
                "timestamp", eventTime.toString(), "estimatedDelivery", promise.toString()), jwt, 201);
        await(() -> get("/api/tracking/shipment/" + id + "/summary", jwt, 200).path("delayed").asBoolean());
        JsonNode alerts = get("/api/tracking/delays", jwt, 200);
        assertEquals(1, alerts.size());

        post("/api/tracking/geofences", Map.of("name", "QA warehouse", "kind", "WAREHOUSE",
                "shipmentId", id, "latitude", 33.57, "longitude", -7.59, "radiusMeters", 100), jwt, 201);
        post("/api/tracking/geofences", Map.of("name", "QA destination", "kind", "DESTINATION",
                "shipmentId", id, "latitude", 33.60, "longitude", -7.59, "radiusMeters", 100), jwt, 201);
        String publicToken = post("/api/tracking/shipment/" + id + "/public-token", Map.of(), jwt, 200)
                .path("token").asText();
        String publicPath = "/api/tracking/public/" + publicToken;
        assertFalse(get(publicPath, null, 200).toString().contains("Private integration address"));
        get("/api/tracking/code/" + code + "/summary", null, 401);
        post("/api/tracking/telemetry", gps(id, 33.57, Instant.now().minusSeconds(2)), token("CLIENT"), 403);

        Instant first = Instant.now().minusSeconds(20).truncatedTo(ChronoUnit.MICROS);
        Instant second = first.plusSeconds(1);
        post("/api/tracking/telemetry", gps(id, 33.57, first), jwt, 202);
        post("/api/tracking/telemetry", gps(id, 33.5701, second), jwt, 202);
        await(() -> {
            var view = get(publicPath, null, 200);
            return view.path("latitude").asDouble() == 33.5701 && "HAVERSINE".equals(view.path("etaSource").asText());
        });
        assertTrue(get("/api/tracking/shipment/" + id + "/summary", jwt, 200).path("geofenceInside").asBoolean());
        post("/api/tracking/telemetry", gps(id, 34.0, first), jwt, 202);
        post("/api/tracking/telemetry", gps(id, 34.0, second), jwt, 202);

        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var response = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + publicPath + "/stream"))
                .timeout(Duration.ofSeconds(45)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").contains("text/event-stream"));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try (InputStream body = response.body(); BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            assertTrue(reader.readLine().startsWith("event:tracking"));
            post("/api/tracking/telemetry", gps(id, 33.58, second.plusSeconds(1)), jwt, 202);
            post("/api/tracking/telemetry", gps(id, 33.581, second.plusSeconds(2)), jwt, 202);
            Future<Boolean> updates = executor.submit(() -> {
                boolean moved = false, heartbeat = false;
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("data:")) moved |= mapper.readTree(line.substring(5)).path("latitude").asDouble() == 33.581;
                    if (line.startsWith(":heartbeat")) heartbeat = true;
                    if (moved && heartbeat) return true;
                }
                return false;
            });
            assertTrue(updates.get(40, TimeUnit.SECONDS), "SSE GPS update and heartbeat");
        } finally {
            executor.shutdownNow();
        }
        await(() -> !get("/api/tracking/shipment/" + id + "/summary", jwt, 200).path("geofenceInside").asBoolean());
        assertEquals(33.581, get(publicPath, null, 200).path("latitude").asDouble());
        String gpsPath = "/api/tracking/shipment/" + id + "/gps";
        JsonNode positions = get(gpsPath, jwt, 200);
        assertEquals(4, positions.size(), "only accepted GPS samples are persisted");
        assertEquals(33.57, positions.get(0).path("latitude").asDouble());
        assertEquals(33.581, positions.get(3).path("latitude").asDouble());
        get(gpsPath, token("CLIENT"), 403);
        get(gpsPath + "/stream", token("CLIENT"), 403);
        var privateResponse = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + gpsPath + "/stream"))
                .header("Authorization", "Bearer " + jwt).timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200, privateResponse.statusCode());
        try (var reader = new BufferedReader(new InputStreamReader(privateResponse.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null && !line.startsWith("data:")) { }
            assertNotNull(line);
            assertEquals(33.581, mapper.readTree(line.substring(5)).path("latitude").asDouble());
        }

        post("/api/tracking/events", Map.of("shipmentId", id, "trackingCode", code,
                "status", "DELIVERED", "location", "Private delivery address"), jwt, 201);
        JsonNode delivered = get(publicPath, null, 200);
        assertEquals("DELIVERED", delivered.path("status").asText());
        assertTrue(delivered.path("latitude").isNull());
        assertTrue(delivered.path("longitude").isNull());
        post("/api/tracking/telemetry", gps(id, 33.57, Instant.now().minusSeconds(1)), jwt, 409);
        assertEquals(0, get("/api/tracking/delays", jwt, 200).size());

        post("/api/tracking/demo?vehicleId=5", Map.of(), token("DRIVER"), 403);
        JsonNode demo = post("/api/tracking/demo?vehicleId=5", Map.of(), jwt, 201);
        long demoId = demo.path("shipmentId").asLong();
        assertTrue(demo.path("trackingCode").asText().startsWith("DEMO-V3-"));
        assertEquals("FALLBACK", demo.path("route").path("source").asText());
        assertEquals(2, demo.path("zones").size());
        assertEquals(5, get("/api/tracking/demo/" + demoId, jwt, 200).path("vehicleId").asLong());
        assertEquals(1, get("/api/tracking/demo", jwt, 200).size());
        post("/api/tracking/telemetry", gps(demoId, 33.57, Instant.now().minusSeconds(1)), jwt, 403);

        streams.stop();
        assertEquals("DOWN", get("/actuator/health", null, 503).path("status").asText());
    }

    private Map<String, Object> gps(long id, double lat, Instant recordedAt) {
        return Map.of("vehicleId", 3L, "shipmentId", id, "lat", lat, "lng", -7.59,
                "speedKmh", 35.0, "recordedAt", recordedAt.toString());
    }

    private String token(String role) {
        return Jwts.builder().subject("qa@example.invalid").claim("role", role)
                .expiration(Date.from(Instant.now().plusSeconds(600))).signWith(KEY).compact();
    }

    private JsonNode get(String path, String jwt, int expected) {
        return request(path, HttpMethod.GET, null, jwt, expected);
    }

    private JsonNode post(String path, Object request, String jwt, int expected) {
        return request(path, HttpMethod.POST, request, jwt, expected);
    }

    private JsonNode request(String path, HttpMethod method, Object request, String jwt, int expected) {
        HttpHeaders headers = new HttpHeaders();
        if (jwt != null) headers.setBearerAuth(jwt);
        if (request != null) headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> response = rest.exchange(path, method, new HttpEntity<>(request, headers), JsonNode.class);
        assertEquals(expected, response.getStatusCode().value(), path);
        return response.getBody();
    }

    private void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(35).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() >= deadline) fail("Timed out waiting for asynchronous Tracking update");
            Thread.sleep(200);
        }
    }
}
