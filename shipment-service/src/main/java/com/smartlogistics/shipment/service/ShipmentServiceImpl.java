package com.smartlogistics.shipment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.shipment.client.ClientIntegrationService;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.*;
import com.smartlogistics.shipment.mapper.ShipmentMapper;
import com.smartlogistics.shipment.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShipmentServiceImpl implements ShipmentService {

    private static final Map<ShipmentStatus, Set<ShipmentStatus>> ALLOWED_TRANSITIONS = buildTransitions();

    private final ShipmentRepository shipmentRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ShipmentStatusHistoryRepository statusHistoryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ClientIntegrationService clientIntegrationService;
    private final ShipmentMapper shipmentMapper;
    private final VolumetricWeightService volumetricWeightService;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public ShipmentResponse createShipment(ShipmentRequest request) {
        return createShipment(request, null);
    }

    @Override
    @Transactional
    public ShipmentResponse createShipment(ShipmentRequest request, String idempotencyKey) {
        String normalizedKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        String requestHash = null;
        IdempotencyRecord record = null;

        if (normalizedKey != null) {
            requestHash = computeSha256(request);
            Optional<IdempotencyRecord> existingOpt = idempotencyRecordRepository.findByIdempotencyKey(normalizedKey);
            if (existingOpt.isPresent()) {
                IdempotencyRecord existing = existingOpt.get();
                if (existing.getExpiresAt() == null || existing.getExpiresAt().isAfter(LocalDateTime.now())) {
                    if (!existing.getRequestHash().equals(requestHash)) {
                        throw new IdempotencyConflictException(
                                "La clé d'idempotence '" + normalizedKey + "' a déjà été utilisée avec un payload différent.");
                    }
                    if (existing.getStatus() == IdempotencyStatus.IN_PROGRESS) {
                        throw new IdempotencyConflictException(
                                "Une requête avec la clé d'idempotence '" + normalizedKey + "' est déjà en cours.");
                    }
                    if (existing.getStatus() == IdempotencyStatus.COMPLETED && existing.getResponseBody() != null) {
                        log.info("Rejeu idempotent pour la clé [{}]", normalizedKey);
                        return deserializeResponse(existing.getResponseBody());
                    }
                }
                record = existing;
            } else {
                record = new IdempotencyRecord();
                record.setIdempotencyKey(normalizedKey);
            }
            record.setRequestHash(requestHash);
            record.setStatus(IdempotencyStatus.IN_PROGRESS);
            record.setCreatedAt(LocalDateTime.now());
            record.setExpiresAt(LocalDateTime.now().plusHours(24));
            record = idempotencyRecordRepository.save(record);
        }

        validateClient(request.clientId());

        String trackingCode = generateUniqueTrackingCode();
        LocalDate estimatedDelivery = request.estimatedDelivery() != null
                ? request.estimatedDelivery()
                : LocalDate.now().plusDays(request.priority() == Priority.EXPRESS ? 2 : 5);

        Shipment shipment = Shipment.builder()
                .trackingCode(trackingCode)
                .clientId(request.clientId())
                .originAddress(request.originAddress().trim())
                .destinationAddress(request.destinationAddress().trim())
                .priority(request.priority())
                .status(ShipmentStatus.CREATED)
                .estimatedDelivery(estimatedDelivery)
                .build();

        BigDecimal totalBillableWeight = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (ParcelRequest parcelReq : request.parcels()) {
            VolumetricWeightService.ParcelWeightResult weights = volumetricWeightService.calculateParcelWeights(parcelReq);
            Parcel parcel = Parcel.builder()
                    .weightKg(parcelReq.weightKg())
                    .volumeM3(weights.volumeM3())
                    .fragile(parcelReq.fragile())
                    .lengthCm(parcelReq.lengthCm())
                    .widthCm(parcelReq.widthCm())
                    .heightCm(parcelReq.heightCm())
                    .volumetricDivisor(weights.volumetricDivisor())
                    .volumetricWeightKg(weights.volumetricWeightKg())
                    .billableWeightKg(weights.billableWeightKg())
                    .build();
            shipment.addParcel(parcel);
            totalBillableWeight = totalBillableWeight.add(weights.billableWeightKg());
        }
        shipment.setTotalBillableWeightKg(totalBillableWeight);

        Shipment saved = shipmentRepository.save(shipment);
        log.info("Expédition créée [id={}, trackingCode={}, clientId={}, billableWeightKg={}]",
                saved.getId(), saved.getTrackingCode(), saved.getClientId(), saved.getTotalBillableWeightKg());

        recordStatusHistory(saved.getId(), null, ShipmentStatus.CREATED, "SHIPMENT_CREATED",
                "client:" + saved.getClientId(), LocalDateTime.now());

        enqueueOutboxEvent(saved, null, ShipmentStatus.CREATED,
                RabbitMQConfig.ROUTING_KEY_CREATED,
                "Expédition " + saved.getTrackingCode() + " créée avec succès.");

        ShipmentResponse response = shipmentMapper.toResponse(saved);
        if (record != null) {
            record.setHttpStatus(HttpStatus.CREATED.value());
            record.setResponseBody(serializeJson(response));
            record.setStatus(IdempotencyStatus.COMPLETED);
            idempotencyRecordRepository.save(record);
        }

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public ShipmentQuoteResponse calculateQuote(ShipmentQuoteRequest request) {
        return volumetricWeightService.calculateQuote(request);
    }

    @Override
    @Transactional(readOnly = true)
    public ShipmentResponse getShipmentById(Long id) {
        return shipmentMapper.toResponse(findShipmentOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ShipmentResponse getShipmentByTrackingCode(String trackingCode) {
        Shipment shipment = shipmentRepository.findByTrackingCode(trackingCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Expédition introuvable avec le code de suivi : " + trackingCode));
        return shipmentMapper.toResponse(shipment);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ShipmentResponse> getShipments(
            ShipmentStatus status,
            Long clientId,
            String trackingCode,
            Pageable pageable
    ) {
        String normalizedCode = (trackingCode != null && !trackingCode.isBlank()) ? trackingCode.trim() : "";
        return shipmentRepository.findByFilters(status, clientId, normalizedCode, pageable)
                .map(shipmentMapper::toResponse);
    }

    @Override
    @Transactional
    public ShipmentResponse updateStatus(Long id, ShipmentStatus newStatus) {
        return updateStatus(id, new StatusUpdateRequest(newStatus), null);
    }

    @Override
    @Transactional
    public ShipmentResponse updateStatus(Long id, StatusUpdateRequest request, String actorId) {
        Shipment shipment = findShipmentOrThrow(id);
        ShipmentStatus currentStatus = shipment.getStatus();
        ShipmentStatus newStatus = request.status();
        LocalDateTime occurredAt = request.occurredAt() != null ? request.occurredAt() : LocalDateTime.now();
        String effectiveActor = (request.actorId() != null && !request.actorId().isBlank())
                ? request.actorId()
                : actorId;

        Optional<ShipmentStatusHistory> latestHistory =
                statusHistoryRepository.findTopByShipmentIdOrderByOccurredAtDesc(id);
        if (latestHistory.isPresent() && occurredAt.isBefore(latestHistory.get().getOccurredAt())) {
            log.warn("Événement antérieur reçu pour expédition {} (occurredAt={} < latest={}) : historique enregistré sans régression de statut.",
                    shipment.getTrackingCode(), occurredAt, latestHistory.get().getOccurredAt());
            recordStatusHistory(id, currentStatus, newStatus, request.reasonCode(), effectiveActor, occurredAt);
            return shipmentMapper.toResponse(shipment);
        }

        if (currentStatus == newStatus) {
            throw new InvalidStatusTransitionException(
                    "L'expédition est déjà au statut : " + currentStatus);
        }

        Set<ShipmentStatus> allowedNext = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of());
        if (!allowedNext.contains(newStatus)) {
            throw new InvalidStatusTransitionException(
                    String.format("Transition de statut interdite : %s -> %s", currentStatus, newStatus));
        }

        shipment.setStatus(newStatus);
        Shipment updated = shipmentRepository.save(shipment);
        log.info("Statut expédition {} mis à jour : {} -> {}",
                updated.getTrackingCode(), currentStatus, newStatus);

        recordStatusHistory(updated.getId(), currentStatus, newStatus, request.reasonCode(), effectiveActor, occurredAt);

        String routingKey = resolveRoutingKey(newStatus);
        String message = String.format("Expédition %s : statut passé de %s à %s.",
                updated.getTrackingCode(), currentStatus, newStatus);
        enqueueOutboxEvent(updated, currentStatus, newStatus, routingKey, message);

        return shipmentMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public ShipmentResponse cancelShipment(Long id) {
        Shipment shipment = findShipmentOrThrow(id);
        ShipmentStatus currentStatus = shipment.getStatus();

        if (currentStatus != ShipmentStatus.CREATED && currentStatus != ShipmentStatus.ASSIGNED) {
            throw new ShipmentCancellationException(
                    "Annulation impossible au statut " + currentStatus
                            + " (autorisée uniquement aux statuts CREATED ou ASSIGNED).");
        }

        shipment.setStatus(ShipmentStatus.CANCELLED);
        Shipment cancelled = shipmentRepository.save(shipment);
        log.info("Expédition {} annulée (ancien statut : {})", cancelled.getTrackingCode(), currentStatus);

        recordStatusHistory(cancelled.getId(), currentStatus, ShipmentStatus.CANCELLED,
                "CLIENT_CANCELLED", null, LocalDateTime.now());

        enqueueOutboxEvent(cancelled, currentStatus, ShipmentStatus.CANCELLED,
                RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED,
                "Expédition " + cancelled.getTrackingCode() + " annulée.");

        return shipmentMapper.toResponse(cancelled);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> getStatusHistory(Long id) {
        findShipmentOrThrow(id);
        return statusHistoryRepository.findByShipmentIdOrderByOccurredAtAsc(id)
                .stream()
                .map(shipmentMapper::toStatusHistoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationLogResponse> getNotifications(Long clientId) {
        var logs = clientId != null
                ? notificationLogRepository.findTop50ByClientIdOrderByCreatedAtDesc(clientId)
                : notificationLogRepository.findTop50ByOrderByCreatedAtDesc();
        return logs.stream().map(shipmentMapper::toNotificationResponse).toList();
    }

    private void validateClient(Long clientId) {
        ClientDto client = clientIntegrationService.getClientById(clientId);
        if (client == null || !client.active()) {
            throw new ClientValidationException("Le client #" + clientId + " est introuvable ou inactif.");
        }
    }

    private void recordStatusHistory(
            Long shipmentId,
            ShipmentStatus previousStatus,
            ShipmentStatus newStatus,
            String reasonCode,
            String actorId,
            LocalDateTime occurredAt
    ) {
        ShipmentStatusHistory history = ShipmentStatusHistory.builder()
                .shipmentId(shipmentId)
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .reasonCode(reasonCode)
                .actorId(actorId)
                .occurredAt(occurredAt != null ? occurredAt : LocalDateTime.now())
                .recordedAt(LocalDateTime.now())
                .build();
        statusHistoryRepository.save(history);
    }

    private void enqueueOutboxEvent(
            Shipment shipment,
            ShipmentStatus previousStatus,
            ShipmentStatus newStatus,
            String routingKey,
            String message
    ) {
        ShipmentNotificationEvent event = new ShipmentNotificationEvent(
                shipment.getId(),
                shipment.getTrackingCode(),
                shipment.getClientId(),
                previousStatus,
                newStatus,
                shipment.getPriority(),
                routingKey,
                message,
                LocalDateTime.now()
        );
        OutboxEvent outbox = OutboxEvent.builder()
                .aggregateId(shipment.getId())
                .routingKey(routingKey)
                .payloadJson(serializeJson(event))
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(LocalDateTime.now())
                .build();
        outboxEventRepository.save(outbox);
    }

    private Shipment findShipmentOrThrow(Long id) {
        return shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expédition introuvable avec l'id : " + id));
    }

    private String generateUniqueTrackingCode() {
        String code;
        do {
            code = "SL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        } while (shipmentRepository.existsByTrackingCode(code));
        return code;
    }

    private String resolveRoutingKey(ShipmentStatus status) {
        return switch (status) {
            case DELIVERED -> RabbitMQConfig.ROUTING_KEY_DELIVERED;
            case DELAYED -> RabbitMQConfig.ROUTING_KEY_DELAYED;
            default -> RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED;
        };
    }

    private String computeSha256(Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(json.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Erreur lors du calcul d'empreinte SHA-256", ex);
        }
    }

    private String serializeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Erreur de sérialisation JSON", ex);
        }
    }

    private ShipmentResponse deserializeResponse(String json) {
        try {
            return objectMapper.readValue(json, ShipmentResponse.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Erreur de désérialisation de la réponse idempotente", ex);
        }
    }

    private static Map<ShipmentStatus, Set<ShipmentStatus>> buildTransitions() {
        Map<ShipmentStatus, Set<ShipmentStatus>> map = new EnumMap<>(ShipmentStatus.class);
        map.put(ShipmentStatus.CREATED, EnumSet.of(ShipmentStatus.ASSIGNED, ShipmentStatus.CANCELLED));
        map.put(ShipmentStatus.ASSIGNED, EnumSet.of(ShipmentStatus.PICKED_UP, ShipmentStatus.CANCELLED));
        map.put(ShipmentStatus.PICKED_UP, EnumSet.of(ShipmentStatus.IN_TRANSIT, ShipmentStatus.DELAYED));
        map.put(ShipmentStatus.IN_TRANSIT, EnumSet.of(
                ShipmentStatus.AT_HUB, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELAYED));
        map.put(ShipmentStatus.AT_HUB, EnumSet.of(
                ShipmentStatus.IN_TRANSIT, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELAYED));
        map.put(ShipmentStatus.OUT_FOR_DELIVERY, EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.DELAYED));
        map.put(ShipmentStatus.DELAYED, EnumSet.of(
                ShipmentStatus.IN_TRANSIT, ShipmentStatus.AT_HUB,
                ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELIVERED));
        map.put(ShipmentStatus.DELIVERED, EnumSet.noneOf(ShipmentStatus.class));
        map.put(ShipmentStatus.CANCELLED, EnumSet.noneOf(ShipmentStatus.class));
        return Collections.unmodifiableMap(map);
    }
}
