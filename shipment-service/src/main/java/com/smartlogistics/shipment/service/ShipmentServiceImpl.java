package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.client.ClientServiceClient;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.Parcel;
import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.Shipment;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.exception.ClientValidationException;
import com.smartlogistics.shipment.exception.InvalidStatusTransitionException;
import com.smartlogistics.shipment.exception.ResourceNotFoundException;
import com.smartlogistics.shipment.exception.ShipmentCancellationException;
import com.smartlogistics.shipment.mapper.ShipmentMapper;
import com.smartlogistics.shipment.messaging.ShipmentEventProducer;
import com.smartlogistics.shipment.repository.NotificationLogRepository;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final ClientServiceClient clientServiceClient;
    private final ShipmentEventProducer eventProducer;
    private final ShipmentMapper shipmentMapper;

    @Override
    @Transactional
    public ShipmentResponse createShipment(ShipmentRequest request) {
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

        for (ParcelRequest parcelReq : request.parcels()) {
            Parcel parcel = Parcel.builder()
                    .weightKg(parcelReq.weightKg())
                    .volumeM3(parcelReq.volumeM3())
                    .fragile(parcelReq.fragile())
                    .build();
            shipment.addParcel(parcel);
        }

        Shipment saved = shipmentRepository.save(shipment);
        log.info("Expédition créée [id={}, trackingCode={}, clientId={}]",
                saved.getId(), saved.getTrackingCode(), saved.getClientId());

        publishStatusEvent(saved, null, ShipmentStatus.CREATED,
                RabbitMQConfig.ROUTING_KEY_CREATED,
                "Expédition " + saved.getTrackingCode() + " créée avec succès.");

        return shipmentMapper.toResponse(saved);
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
        String normalizedCode = (trackingCode != null && !trackingCode.isBlank()) ? trackingCode.trim() : null;
        return shipmentRepository.findByFilters(status, clientId, normalizedCode, pageable)
                .map(shipmentMapper::toResponse);
    }

    @Override
    @Transactional
    public ShipmentResponse updateStatus(Long id, ShipmentStatus newStatus) {
        Shipment shipment = findShipmentOrThrow(id);
        ShipmentStatus currentStatus = shipment.getStatus();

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

        String routingKey = resolveRoutingKey(newStatus);
        String message = String.format("Expédition %s : statut passé de %s à %s.",
                updated.getTrackingCode(), currentStatus, newStatus);
        publishStatusEvent(updated, currentStatus, newStatus, routingKey, message);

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

        publishStatusEvent(cancelled, currentStatus, ShipmentStatus.CANCELLED,
                RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED,
                "Expédition " + cancelled.getTrackingCode() + " annulée.");

        return shipmentMapper.toResponse(cancelled);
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
        try {
            ClientDto client = clientServiceClient.getClientById(clientId);
            if (client == null || !client.active()) {
                throw new ClientValidationException("Le client #" + clientId + " est introuvable ou inactif.");
            }
        } catch (FeignException.NotFound ex) {
            throw new ClientValidationException("Client introuvable avec l'identifiant : " + clientId);
        } catch (FeignException ex) {
            throw new ClientValidationException(
                    "Impossible de valider le client #" + clientId + " auprès de client-service.");
        }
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

    private void publishStatusEvent(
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
        eventProducer.publishNotification(event);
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
