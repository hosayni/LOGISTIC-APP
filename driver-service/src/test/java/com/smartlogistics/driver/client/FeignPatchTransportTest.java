package com.smartlogistics.driver.client;

import com.smartlogistics.driver.dto.ShipmentStatusUpdateRequest;
import com.smartlogistics.driver.dto.VehicleStatusUpdateRequest;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = FeignPatchTransportTest.Config.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.cloud.config.enabled=false", "eureka.client.enabled=false"})
class FeignPatchTransportTest {

    private static final List<Request> REQUESTS = new CopyOnWriteArrayList<>();
    private static final HttpServer SERVER = createServer();

    @Autowired VehicleFeignClient vehicles;
    @Autowired ShipmentFeignClient shipments;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + SERVER.getAddress().getPort();
        registry.add("spring.cloud.openfeign.client.config.vehicle-service.url", () -> url);
        registry.add("spring.cloud.openfeign.client.config.shipment-service.url", () -> url);
    }

    @AfterAll
    static void stopServer() {
        SERVER.stop(0);
    }

    @Test
    void actualFeignClientsSendPatchForReservationAndRelease() {
        vehicles.updateVehicleStatus(1L, new VehicleStatusUpdateRequest("IN_USE"));
        shipments.updateShipmentStatus(2L, new ShipmentStatusUpdateRequest("ASSIGNED"));
        shipments.updateShipmentStatus(2L, new ShipmentStatusUpdateRequest("DELIVERED"));
        vehicles.updateVehicleStatus(1L, new VehicleStatusUpdateRequest("AVAILABLE"));

        assertThat(REQUESTS).containsExactly(
                new Request("PATCH", "/api/vehicles/1/status", "{\"status\":\"IN_USE\"}"),
                new Request("PATCH", "/api/shipments/2/status", "{\"status\":\"ASSIGNED\"}"),
                new Request("PATCH", "/api/shipments/2/status", "{\"status\":\"DELIVERED\"}"),
                new Request("PATCH", "/api/vehicles/1/status", "{\"status\":\"AVAILABLE\"}"));
    }

    private static HttpServer createServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                REQUESTS.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), body));
                byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                try (var stream = exchange.getResponseBody()) {
                    stream.write(response);
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot start local transport test server", ex);
        }
    }

    record Request(String method, String path, String body) { }

    @Configuration(proxyBeanMethods = false)
    @EnableFeignClients(clients = { VehicleFeignClient.class, ShipmentFeignClient.class })
    @ImportAutoConfiguration({FeignAutoConfiguration.class, JacksonAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class})
    static class Config { }
}
