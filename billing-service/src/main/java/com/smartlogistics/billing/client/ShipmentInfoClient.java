package com.smartlogistics.billing.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class ShipmentInfoClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentBillingInfo(
            Long id,
            String trackingCode,
            Long clientId,
            String paymentMode,
            BigDecimal shippingPrice,
            BigDecimal codAmount,
            String paymentStatus
    ) {}

    private final RestClient restClient;
    private final boolean enabled;

    public ShipmentInfoClient(
            @Value("${billing.shipment-service-url:${SHIPMENT_SERVICE_URL:http://shipment-service:8082}}") String shipmentServiceUrl,
            @Value("${billing.shipment-lookup.enabled:true}") boolean enabled) {
        this.restClient = RestClient.builder().baseUrl(shipmentServiceUrl).build();
        this.enabled = enabled;
    }

    public Optional<ShipmentBillingInfo> findById(Long shipmentId) {
        if (!enabled || shipmentId == null) {
            return Optional.empty();
        }
        try {
            ShipmentBillingInfo info = restClient.get()
                    .uri("/api/shipments/{id}", shipmentId)
                    .retrieve()
                    .body(ShipmentBillingInfo.class);
            return Optional.ofNullable(info);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }
}
