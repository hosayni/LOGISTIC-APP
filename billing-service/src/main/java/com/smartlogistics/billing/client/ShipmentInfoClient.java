package com.smartlogistics.billing.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class ShipmentInfoClient {

    private static final String SHIPMENT_SERVICE_ID = "shipment-service";

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShipmentBillingInfo(
            Long id,
            String trackingCode,
            Long clientId,
            String paymentMode,
            BigDecimal shippingPrice,
            BigDecimal codAmount,
            String paymentStatus,
            String shippingFeeStatus,
            String codStatus,
            Boolean feeExempt
    ) {
        public ShipmentBillingInfo(
                Long id,
                String trackingCode,
                Long clientId,
                String paymentMode,
                BigDecimal shippingPrice,
                BigDecimal codAmount,
                String paymentStatus
        ) {
            this(id, trackingCode, clientId, paymentMode, shippingPrice, codAmount, paymentStatus,
                    "COD".equalsIgnoreCase(paymentMode) ? "UNPAID" : paymentStatus,
                    "COD".equalsIgnoreCase(paymentMode) ? paymentStatus : "NOT_APPLICABLE",
                    false);
        }

        public ShipmentBillingInfo(
                Long id,
                String trackingCode,
                Long clientId,
                String paymentMode,
                BigDecimal shippingPrice,
                BigDecimal codAmount,
                String paymentStatus,
                String shippingFeeStatus,
                String codStatus
        ) {
            this(id, trackingCode, clientId, paymentMode, shippingPrice, codAmount, paymentStatus,
                    shippingFeeStatus, codStatus, false);
        }
    }

    private final RestClient restClient;
    private final String fallbackBaseUrl;
    private final ObjectProvider<LoadBalancerClient> loadBalancerClientProvider;
    private final boolean enabled;

    public ShipmentInfoClient(
            @Value("${billing.shipment-service-url:${SHIPMENT_SERVICE_URL:http://shipment-service:8082}}") String shipmentServiceUrl,
            @Value("${billing.shipment-lookup.enabled:true}") boolean enabled) {
        this(shipmentServiceUrl, enabled, null);
    }

    @Autowired
    public ShipmentInfoClient(
            @Value("${billing.shipment-service-url:${SHIPMENT_SERVICE_URL:http://shipment-service:8082}}") String shipmentServiceUrl,
            @Value("${billing.shipment-lookup.enabled:true}") boolean enabled,
            ObjectProvider<LoadBalancerClient> loadBalancerClientProvider) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.fallbackBaseUrl = shipmentServiceUrl.endsWith("/")
                ? shipmentServiceUrl.substring(0, shipmentServiceUrl.length() - 1)
                : shipmentServiceUrl;
        this.loadBalancerClientProvider = loadBalancerClientProvider;
        this.enabled = enabled;
    }

    public Optional<ShipmentBillingInfo> findById(Long shipmentId) {
        if (!enabled || shipmentId == null) {
            return Optional.empty();
        }
        String baseUrl = resolveBaseUrl();
        try {
            ShipmentBillingInfo info = restClient.get()
                    .uri(baseUrl + "/api/shipments/internal/{id}/payment-info", shipmentId)
                    .retrieve()
                    .body(ShipmentBillingInfo.class);
            return Optional.ofNullable(info);
        } catch (HttpClientErrorException.NotFound internalNotFound) {
            try {
                ShipmentBillingInfo fallback = restClient.get()
                        .uri(baseUrl + "/api/shipments/{id}", shipmentId)
                        .retrieve()
                        .body(ShipmentBillingInfo.class);
                return Optional.ofNullable(fallback);
            } catch (HttpClientErrorException.NotFound ex) {
                return Optional.empty();
            }
        }
    }

    private String resolveBaseUrl() {
        LoadBalancerClient lb = loadBalancerClientProvider != null
                ? loadBalancerClientProvider.getIfAvailable()
                : null;
        if (lb != null) {
            ServiceInstance instance = lb.choose(SHIPMENT_SERVICE_ID);
            if (instance != null && instance.getUri() != null) {
                String uri = instance.getUri().toString();
                return uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
            }
        }
        return fallbackBaseUrl;
    }
}
