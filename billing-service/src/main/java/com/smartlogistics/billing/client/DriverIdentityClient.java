package com.smartlogistics.billing.client;

import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class DriverIdentityClient {

    private final RestClient restClient;
    private final boolean enabled;

    public DriverIdentityClient(
            @Value("${billing.driver-service-url:${DRIVER_SERVICE_URL:http://driver-service:8084}}") String driverServiceUrl,
            @Value("${billing.driver-lookup.enabled:true}") boolean enabled) {
        this.restClient = RestClient.builder().baseUrl(driverServiceUrl).build();
        this.enabled = enabled;
    }

    public Optional<Long> findDriverIdByUserId(Long userId) {
        if (!enabled || userId == null) {
            return Optional.empty();
        }
        try {
            Long id = restClient.get()
                    .uri("/api/drivers/internal/by-user/{userId}", userId)
                    .retrieve()
                    .body(Long.class);
            return Optional.ofNullable(id);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }
}
