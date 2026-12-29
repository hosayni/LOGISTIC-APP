package com.smartlogistics.billing.batch;

import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.time.LocalDate;
import java.util.Objects;

@Component
public class DeliveryMetricsClient {
    public record Metrics(int total, int delivered, int delayed, int onTime, int datedDeliveries, int failed) {}

    private final DiscoveryClient discovery;
    private final RestClient client;

    public DeliveryMetricsClient(DiscoveryClient discovery) {
        this.discovery = discovery;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(10000);
        client = RestClient.builder().requestFactory(factory).build();
    }

    public Metrics day(LocalDate day) {
        var server = discovery.getInstances("shipment-service").stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Service expéditions indisponible"));
        return Objects.requireNonNull(client.get()
                .uri(server.getUri().resolve("/api/shipments/internal/metrics/" + day))
                .retrieve().body(Metrics.class), "Indicateurs de livraison indisponibles");
    }
}
