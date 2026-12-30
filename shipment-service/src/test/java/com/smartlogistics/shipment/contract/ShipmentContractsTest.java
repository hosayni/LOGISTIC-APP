package com.smartlogistics.shipment.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartlogistics.shipment.client.ShipmentPriceClient;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.controller.ParcelOperations;
import com.smartlogistics.shipment.controller.PlanningController;
import com.smartlogistics.shipment.dto.ClientDto;
import com.smartlogistics.shipment.dto.ShipmentNotificationEvent;
import com.smartlogistics.shipment.dto.ShipmentResponse;
import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.PaymentStatus;
import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShipmentContractsTest {

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void clientServiceContractMatchesClientDtoAndPositionLookup() throws Exception {
        String clientJson = """
                {
                  "id": 7,
                  "fullName": "Societe Atlas",
                  "email": "contact@atlas.ma",
                  "phone": "+212600000000",
                  "active": true,
                  "extraFutureField": "ignored",
                  "addresses": [
                    {
                      "street": "10 Bd Zerktouni",
                      "city": "Casablanca",
                      "postalCode": "20000",
                      "country": "Maroc",
                      "type": "SHIPPING",
                      "validationStatus": "VERIFIED",
                      "latitude": 33.5883,
                      "longitude": -7.6114
                    }
                  ]
                }
                """;
        ClientDto dto = mapper.readValue(clientJson, ClientDto.class);
        assertEquals(7L, dto.id());
        assertEquals("contact@atlas.ma", dto.email());
        assertTrue(dto.active());
        assertTrue(dto.positionFor("10 Bd Zerktouni, Casablanca, 20000, Maroc").isPresent());
    }

    @Test
    void billingServicePricePaymentInfoAndRoutingKeysMatch() throws Exception {
        ShipmentPriceClient.Metrics metrics = new ShipmentPriceClient.Metrics(
                new BigDecimal("2.50"), new BigDecimal("0.04"), BigDecimal.ZERO, "EXPRESS");
        JsonNode metricsNode = mapper.readTree(mapper.writeValueAsString(metrics));
        assertHasFields(metricsNode, Set.of("weightKg", "volumeM3", "distanceKm", "priority"));

        ParcelOperations.PaymentInfo info = new ParcelOperations.PaymentInfo(
                10L, "SL-10", 7L, PaymentMode.COD,
                new BigDecimal("45.00"), new BigDecimal("350.00"),
                PaymentStatus.UNPAID, PaymentStatus.PAID, PaymentStatus.UNPAID, false);
        JsonNode infoNode = mapper.readTree(mapper.writeValueAsString(info));
        assertHasFields(infoNode, Set.of(
                "id", "trackingCode", "clientId", "paymentMode",
                "shippingPrice", "codAmount", "paymentStatus",
                "shippingFeeStatus", "codStatus", "feeExempt"));

        assertEquals("payment.confirmed", RabbitMQConfig.ROUTING_KEY_PAYMENT_CONFIRMED);
        assertEquals("notification.shipment.delivered", RabbitMQConfig.ROUTING_KEY_DELIVERED);
        assertEquals("notification.shipment.cancelled", RabbitMQConfig.ROUTING_KEY_CANCELLED);
        assertEquals("notification.shipment.lost", RabbitMQConfig.ROUTING_KEY_LOST);
        assertEquals("logistics.notifications.exchange", RabbitMQConfig.EXCHANGE_NOTIFICATIONS);

        ShipmentNotificationEvent event = new ShipmentNotificationEvent(
                10L, "SL-10", 7L, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELIVERED,
                Priority.STANDARD, RabbitMQConfig.ROUTING_KEY_DELIVERED, "Livree",
                LocalDateTime.of(2026, 12, 30, 12, 0), new BigDecimal("45.00"));
        JsonNode eventNode = mapper.readTree(mapper.writeValueAsString(event));
        assertHasFields(eventNode, Set.of(
                "shipmentId", "trackingCode", "clientId", "newStatus",
                "priority", "shippingPrice", "timestamp"));
    }

    @Test
    void driverServicePlanningManifestAndRescueContractsMatch() throws Exception {
        PlanningController.Candidate candidate = new PlanningController.Candidate(
                11L, "SL-11", "Rabat", Priority.EXPRESS, ShipmentStatus.CREATED,
                4.2, 0.08, "CASA-01", null, null, null,
                34.0209, -6.8416, PaymentMode.PREPAID,
                PaymentStatus.PAID, PaymentStatus.PAID, PaymentStatus.NOT_APPLICABLE, true);
        JsonNode candidateNode = mapper.readTree(mapper.writeValueAsString(candidate));
        assertHasFields(candidateNode, Set.of(
                "id", "priority", "totalWeightKg", "totalVolumeM3",
                "hub", "blocked", "deliveryLat", "deliveryLng",
                "paymentMode", "paymentStatus", "shippingFeeStatus", "codStatus", "feeExempt"));

        ParcelOperations.Manifest manifest = new ParcelOperations.Manifest(
                99L, 5L, List.of(11L), "CASA-01", "RABAT-01");
        JsonNode manifestNode = mapper.readTree(mapper.writeValueAsString(manifest));
        assertHasFields(manifestNode, Set.of(
                "routePlanId", "driverUserId", "shipmentIds", "originHub", "destinationHub"));

        ParcelOperations.Rescue rescue = new ParcelOperations.Rescue(99L, 5L, 8L, List.of(11L));
        JsonNode rescueNode = mapper.readTree(mapper.writeValueAsString(rescue));
        assertHasFields(rescueNode, Set.of("planId", "previousUser", "nextUser", "shipments"));
    }

    @Test
    void trackingServiceEventSnapshotAndWildcardRoutingMatch() throws Exception {
        for (String key : List.of(
                RabbitMQConfig.ROUTING_KEY_CREATED,
                RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED,
                RabbitMQConfig.ROUTING_KEY_DELIVERED,
                RabbitMQConfig.ROUTING_KEY_DELAYED,
                RabbitMQConfig.ROUTING_KEY_CANCELLED,
                RabbitMQConfig.ROUTING_KEY_LOST)) {
            assertTrue(key.startsWith("notification.shipment."),
                    "Routing key must match tracking wildcard notification.shipment.#: " + key);
        }

        ShipmentResponse response = new ShipmentResponse(
                12L, "SL-12", 7L, "Casa", "Fes", Priority.STANDARD,
                ShipmentStatus.IN_TRANSIT, LocalDate.of(2027, 1, 2),
                3.0, 0.05, new BigDecimal("3.00"), PaymentMode.PREPAID,
                null, BigDecimal.ZERO, LocalDateTime.of(2026, 12, 30, 10, 0),
                List.of(), new BigDecimal("50.00"), PaymentStatus.PAID,
                PaymentStatus.PAID, PaymentStatus.NOT_APPLICABLE, false, true);
        JsonNode responseNode = mapper.readTree(mapper.writeValueAsString(response));
        assertHasFields(responseNode, Set.of(
                "id", "trackingCode", "clientId", "status",
                "estimatedDelivery", "createdAt", "delayed"));
    }

    private static void assertHasFields(JsonNode node, Set<String> expected) {
        for (String field : expected) {
            assertTrue(node.has(field), "Missing contract JSON field '" + field + "' in " + node);
        }
    }
}
