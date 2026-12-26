package com.smartlogistics.vehicle.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaComplianceEventPublisher implements ComplianceEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.compliance.blocked-topic:vehicle.compliance.blocked.v1}")
    private String complianceBlockedTopic;

    @Override
    public void publishVehicleComplianceBlocked(Long vehicleId, Long documentId, VehicleDocumentType docType, LocalDate expiryDate) {
        try {
            Map<String, Object> payload = Map.of(
                    "eventType", "vehicle.compliance.blocked.v1",
                    "vehicleId", vehicleId,
                    "documentId", documentId,
                    "docType", docType.name(),
                    "expiryDate", expiryDate.toString(),
                    "blockedAt", Instant.now().toString()
            );
            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(complianceBlockedTopic, String.valueOf(vehicleId), json);
            log.info("Published {} for vehicleId={} documentId={}", complianceBlockedTopic, vehicleId, documentId);
        } catch (Exception ex) {
            log.warn("Failed to publish {} for vehicleId={}: {}", complianceBlockedTopic, vehicleId, ex.getMessage());
        }
    }
}
