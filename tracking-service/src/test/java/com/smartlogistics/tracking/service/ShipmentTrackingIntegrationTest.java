package com.smartlogistics.tracking.service;

import com.smartlogistics.tracking.entity.TrackingStatus;
import com.smartlogistics.tracking.messaging.ShipmentNotificationListener;
import com.smartlogistics.tracking.messaging.TrackingEventProducer;
import com.smartlogistics.tracking.repository.ShipmentTrackingSummaryRepository;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:trackingintegration;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.kafka.streams.auto-startup=false", "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false", "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.cloud.config.enabled=false", "eureka.client.enabled=false",
        "tracking.shipment.sync.enabled=true", "management.health.rabbit.enabled=false"
})
@AutoConfigureMockMvc
class ShipmentTrackingIntegrationTest {
    private static final javax.crypto.SecretKey KEY = Jwts.SIG.HS256.key().build();
    private static final AtomicReference<String> STATUS = new AtomicReference<>("CREATED");
    private static final HttpServer UPSTREAM = startUpstream();

    @Autowired MockMvc mvc;
    @Autowired ShipmentTrackingSummaryRepository summaries;
    @Autowired ShipmentNotificationListener notifications;
    @Autowired PublicTrackingService publicTracking;
    @MockitoBean TrackingEventProducer producer;

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry registry) {
        registry.add("tracking.shipment.url", () -> "http://localhost:" + UPSTREAM.getAddress().getPort());
        registry.add("app.jwt.secret", () -> Encoders.BASE64.encode(KEY.getEncoded()));
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.stop(0);
    }

    @Test
    void importsExistingShipmentThenProcessesDeliveryNotificationExactlyOnce() throws Exception {
        assertFalse(summaries.existsById(813L));
        String jwt = Jwts.builder().subject("qa@example.invalid").claim("role", "ADMIN")
                .expiration(Date.from(Instant.now().plusSeconds(300))).signWith(KEY).compact();

        mvc.perform(get("/api/tracking/code/SL-QA-INTEGRATION/summary").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipmentId").value(813))
                .andExpect(jsonPath("$.currentStatus").value("CREATED"));
        mvc.perform(get("/api/tracking/code/SL-QA-INTEGRATION").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));

        var summary = summaries.findById(813L).orElseThrow();
        summary.setLatitude(33.57);
        summary.setLongitude(-7.59);
        summaries.save(summary);
        String publicToken = publicTracking.issue(813L);

        STATUS.set("DELIVERED");
        String payload = """
                {"shipmentId":813,"trackingCode":"SL-QA-INTEGRATION","newStatus":"DELIVERED","timestamp":"%s"}
                """.formatted(Instant.now().toString().replace("Z", ""));
        Message message = new Message(payload.getBytes(StandardCharsets.UTF_8));
        notifications.receive(message);
        notifications.receive(message);
        mvc.perform(get("/api/tracking/code/SL-QA-INTEGRATION").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/tracking/public/" + publicToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(TrackingStatus.DELIVERED.name()))
                .andExpect(jsonPath("$.latitude").doesNotExist());
    }

    private static HttpServer startUpstream() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/shipments", exchange -> {
                String value = exchange.getRequestURI().getPath().endsWith("/notifications") ? "[]" :
                        """
                        {"id":813,"trackingCode":"SL-QA-INTEGRATION","clientId":22,
                         "status":"%s","estimatedDelivery":"%s","createdAt":"2026-12-25T12:00:00"}
                        """.formatted(STATUS.get(), LocalDate.now().plusDays(1));
                byte[] body = value.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) { output.write(body); }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

}
