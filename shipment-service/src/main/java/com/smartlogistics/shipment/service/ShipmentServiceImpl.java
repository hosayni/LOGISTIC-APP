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
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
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
    private static final BigDecimal COD_FEE_RATE = new BigDecimal("0.02");
    private static final BigDecimal COD_MIN_FEE = new BigDecimal("10.00");

    private final ShipmentRepository shipmentRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ShipmentStatusHistoryRepository statusHistoryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final ClientIntegrationService clientIntegrationService;
    private final ShipmentMapper shipmentMapper;
    private final VolumetricWeightService volumetricWeightService;
    private final ObjectMapper objectMapper;
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartlogistics.shipment.client.ShipmentPriceClient prices;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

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

        ClientDto client = validateClient(request.clientId());

        PaymentMode paymentMode = request.paymentMode() != null ? request.paymentMode() : PaymentMode.PREPAID;
        BigDecimal codAmount = null;
        BigDecimal codFeeAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (paymentMode == PaymentMode.COD) {
            if (request.codAmount() == null || request.codAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessRuleException("Le montant COD doit être strictement positif en mode COD.");
            }
            codAmount = request.codAmount().setScale(2, RoundingMode.HALF_UP);
            codFeeAmount = computeCodFee(codAmount);
        }

        String trackingCode = generateUniqueTrackingCode();
        LocalDate estimatedDelivery = request.estimatedDelivery() != null
                ? request.estimatedDelivery()
                : LocalDate.now().plusDays(request.priority() == Priority.EXPRESS ? 2 : 5);

        Shipment shipment = Shipment.builder()
                .trackingCode(trackingCode)
                .clientId(request.clientId())
                .recipientEmail(request.recipientEmail())
                .originAddress(request.originAddress().trim())
                .destinationAddress(request.destinationAddress().trim())
                .priority(request.priority())
                .status(ShipmentStatus.CREATED)
                .estimatedDelivery(estimatedDelivery)
                .paymentMode(paymentMode)
                .paymentStatus(PaymentStatus.UNPAID)
                .shippingFeeStatus(PaymentStatus.UNPAID)
                .codStatus(paymentMode == PaymentMode.COD ? PaymentStatus.UNPAID : PaymentStatus.NOT_APPLICABLE)
                .codAmount(codAmount)
                .codFeeAmount(codFeeAmount)
                .build();

        client.positionFor(shipment.getDestinationAddress()).ifPresent(address -> {
            shipment.setDeliveryLat(address.latitude());
            shipment.setDeliveryLng(address.longitude());
        });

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
        if (prices != null) {
            BigDecimal volume = shipment.getParcels().stream().map(Parcel::getVolumeM3)
                    .filter(java.util.Objects::nonNull).map(BigDecimal::valueOf).reduce(BigDecimal.ZERO, BigDecimal::add);
            try {
                BigDecimal price = prices.price(new com.smartlogistics.shipment.client.ShipmentPriceClient.Metrics(
                        totalBillableWeight, volume, BigDecimal.ZERO, request.priority().name()));
                if (price != null && price.signum() > 0) shipment.setShippingPrice(price.add(codFeeAmount));
            } catch (feign.FeignException unavailable) {
                log.warn("Tarification indisponible, contrôle manuel requis pour {}", trackingCode);
            }
        }

        Shipment saved = shipmentRepository.save(shipment);
        log.info("Expédition créée [id={}, trackingCode={}, clientId={}, paymentMode={}, billableWeightKg={}]",
                saved.getId(), saved.getTrackingCode(), saved.getClientId(),
                saved.getPaymentMode(), saved.getTotalBillableWeightKg());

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
        return getShipments(status, clientId, null, trackingCode, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ShipmentResponse> getShipments(
            ShipmentStatus status,
            Long clientId,
            Long driverUserId,
            String trackingCode,
            Pageable pageable
    ) {
        String normalizedCode = (trackingCode != null && !trackingCode.isBlank()) ? trackingCode.trim() : "";
        return shipmentRepository.findByFilters(status, clientId, driverUserId, normalizedCode, pageable)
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
        if (shipment.getRoutePlanId() != null && actorId != null && !actorId.isBlank())
            throw new BusinessRuleException("Utilisez le scan ou la cloture de mission pour cette tournee");
        ShipmentStatus currentStatus = shipment.getStatus();
        ShipmentStatus newStatus = request.status();
        if (currentStatus == ShipmentStatus.CREATED && newStatus == ShipmentStatus.ASSIGNED
                && returnRequestRepository.existsByReturnShipmentIdAndStatus(id, ReturnStatus.REQUESTED))
            throw new BusinessRuleException("Retour en attente d'approbation");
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

        if (newStatus == ShipmentStatus.DELIVERED && shipment.getParcels().stream().anyMatch(p -> p.getAnomaly() != null))
            throw new BusinessRuleException("Un litige colis reste ouvert");
        if (currentStatus == newStatus && shipment.getRoutePlanId() != null && actorId == null
                && (newStatus == ShipmentStatus.DELIVERED || newStatus == ShipmentStatus.FAILED
                    || newStatus == ShipmentStatus.RETURN_IN_PROGRESS))
            return shipmentMapper.toResponse(shipment);
        if (currentStatus == newStatus) {
            throw new InvalidStatusTransitionException(
                    "L'expédition est déjà au statut : " + currentStatus);
        }

        Set<ShipmentStatus> allowedNext = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of());
        if (!allowedNext.contains(newStatus)) {
            throw new InvalidStatusTransitionException(
                    String.format("Transition de statut interdite : %s -> %s", currentStatus, newStatus));
        }

        if (currentStatus == ShipmentStatus.FAILED &&
                (newStatus == ShipmentStatus.ASSIGNED || newStatus == ShipmentStatus.OUT_FOR_DELIVERY)) {
            String block = DispatchRules.retryBlock(shipment, LocalDate.now());
            if (block != null) throw new BusinessRuleException(block);
        }
        if (newStatus == ShipmentStatus.FAILED) {
            String reason = request.reasonCode();
            shipment.setReviewReason("INVALID_ADDRESS".equals(reason) || "DAMAGED".equals(reason) ? reason : null);
            shipment.setRetryOn(request.retryOn());
        }
        if (newStatus == ShipmentStatus.DELAYED) {
            shipment.setDelayed(true);
        }
        shipment.setStatus(newStatus);
        if (currentStatus == ShipmentStatus.ASSIGNED
                && (newStatus == ShipmentStatus.CREATED || newStatus == ShipmentStatus.AT_HUB)) {
            shipment.setDriverUserId(null);
            shipment.setRoutePlanId(null);
        }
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
    public ShipmentResponse updateCodAmount(Long id, BigDecimal codAmount) {
        Shipment shipment = findShipmentOrThrow(id);
        if (shipment.getStatus() != ShipmentStatus.CREATED && shipment.getStatus() != ShipmentStatus.ASSIGNED) {
            throw new BusinessRuleException(
                    "Modification du montant COD interdite au statut " + shipment.getStatus()
                            + " (autorisée uniquement avant PICKED_UP).");
        }
        if (shipment.effectiveShippingFeeStatus() == PaymentStatus.PAID
                || shipment.effectiveCodStatus() == PaymentStatus.PAID) {
            throw new BusinessRuleException(
                    "Modification du montant COD interdite : l'expédition a déjà un paiement confirmé.");
        }
        if (codAmount == null || codAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Le montant COD doit être strictement positif.");
        }
        BigDecimal normalized = codAmount.setScale(2, RoundingMode.HALF_UP);
        shipment.setPaymentMode(PaymentMode.COD);
        shipment.setCodStatus(PaymentStatus.UNPAID);
        shipment.setPaymentStatus(PaymentStatus.UNPAID);
        shipment.setCodAmount(normalized);
        BigDecimal newFee = computeCodFee(normalized);
        if (shipment.getShippingPrice() != null)
            shipment.setShippingPrice(shipment.getShippingPrice().subtract(shipment.getCodFeeAmount()).add(newFee));
        shipment.setCodFeeAmount(newFee);
        Shipment saved = shipmentRepository.save(shipment);
        return shipmentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ShipmentResponse repriceShipment(Long id) {
        Shipment shipment = findShipmentOrThrow(id);
        if (shipment.effectiveShippingFeeStatus() == PaymentStatus.PAID
                || shipment.effectiveCodStatus() == PaymentStatus.PAID) {
            throw new BusinessRuleException("Recalcul tarifaire interdit : l'expédition est déjà payée.");
        }
        if (prices == null) {
            throw new BusinessRuleException("Service de tarification indisponible.");
        }
        BigDecimal billableWeight = shipment.getTotalBillableWeightKg() != null
                ? shipment.getTotalBillableWeightKg()
                : shipment.getParcels().stream()
                        .map(p -> p.getBillableWeightKg() != null ? p.getBillableWeightKg() : BigDecimal.valueOf(p.getWeightKg() != null ? p.getWeightKg() : 0.0))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal volume = shipment.getParcels().stream()
                .map(Parcel::getVolumeM3)
                .filter(Objects::nonNull)
                .map(BigDecimal::valueOf)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal basePrice;
        try {
            basePrice = prices.price(new com.smartlogistics.shipment.client.ShipmentPriceClient.Metrics(
                    billableWeight, volume, BigDecimal.ZERO, shipment.getPriority().name()));
        } catch (feign.FeignException ex) {
            log.warn("Recalcul tarifaire impossible pour {} : {}", shipment.getTrackingCode(), ex.getMessage());
            throw new BusinessRuleException("Tarif automatique indisponible : service facturation inaccessible.");
        }
        if (basePrice == null || basePrice.signum() <= 0) {
            throw new BusinessRuleException("Tarif automatique indisponible : vérifiez la règle tarifaire active.");
        }
        BigDecimal codFee = shipment.getPaymentMode() == PaymentMode.COD && shipment.getCodFeeAmount() != null
                ? shipment.getCodFeeAmount()
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        shipment.setShippingPrice(basePrice.add(codFee).setScale(2, RoundingMode.HALF_UP));
        return shipmentMapper.toResponse(shipmentRepository.save(shipment));
    }

    @Override
    @Transactional
    public ShipmentResponse cancelShipment(Long id) {
        return cancelShipment(id, false);
    }

    @Override
    @Transactional
    public ShipmentResponse cancelShipment(Long id, boolean clientRequested) {
        Shipment shipment = findShipmentOrThrow(id);
        ShipmentStatus currentStatus = shipment.getStatus();

        if (clientRequested && currentStatus != ShipmentStatus.CREATED) {
            throw new ShipmentCancellationException(
                    "Annulation client impossible au statut " + currentStatus
                            + " (autorisée uniquement tant que l'expédition est CREATED).");
        }
        if (currentStatus != ShipmentStatus.CREATED && currentStatus != ShipmentStatus.ASSIGNED) {
            throw new ShipmentCancellationException(
                    "Annulation impossible au statut " + currentStatus
                            + " (autorisée uniquement aux statuts CREATED ou ASSIGNED).");
        }
        if (shipment.getRoutePlanId() != null) {
            throw new ShipmentCancellationException(
                    "Annulation impossible : l'expédition " + shipment.getTrackingCode()
                            + " est rattachée à la tournée active #" + shipment.getRoutePlanId()
                            + ". Veuillez d'abord annuler ou retirer la mission côté exploitation.");
        }

        shipment.setStatus(ShipmentStatus.CANCELLED);
        Shipment cancelled = shipmentRepository.save(shipment);
        log.info("Expédition {} annulée (ancien statut : {})", cancelled.getTrackingCode(), currentStatus);

        recordStatusHistory(cancelled.getId(), currentStatus, ShipmentStatus.CANCELLED,
                "CLIENT_CANCELLED", null, LocalDateTime.now());

        String routingKey = cancelled.effectiveShippingFeeStatus() == PaymentStatus.PAID
                ? RabbitMQConfig.ROUTING_KEY_CANCELLED
                : RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED;
        enqueueOutboxEvent(cancelled, currentStatus, ShipmentStatus.CANCELLED,
                routingKey,
                "Expédition " + cancelled.getTrackingCode() + " annulée.");

        return shipmentMapper.toResponse(cancelled);
    }

    @Override
    @Transactional
    public ReturnRequestResponse createReturnRequest(Long originalShipmentId, String reason) {
        return createReturnRequest(originalShipmentId, reason, null);
    }

    @Override
    @Transactional
    public ReturnRequestResponse createReturnRequest(Long originalShipmentId, String reason, List<Long> parcelIds) {
        Shipment original = shipmentRepository.lockShipment(originalShipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Expédition introuvable"));
        if (original.getStatus() != ShipmentStatus.DELIVERED)
            throw new BusinessRuleException("Retour client possible uniquement après livraison");
        var selected = original.getParcels().stream()
                .filter(p -> parcelIds == null || parcelIds.contains(p.getId())).toList();
        if (selected.isEmpty() || (parcelIds != null && selected.size() != parcelIds.size()))
            throw new BusinessRuleException("Sélection de colis invalide");
        var previous = returnRequestRepository.findByOriginalShipmentIdOrderByCreatedAtDesc(originalShipmentId);
        for (ReturnRequest prior : previous) {
            if (prior.getStatus() == ReturnStatus.REJECTED) {
                continue;
            }
            for (Parcel p : findShipmentOrThrow(prior.getReturnShipmentId()).getParcels()) {
                if (p.getReturnedFromParcelId() == null || selected.stream().anyMatch(s -> p.getReturnedFromParcelId().equals(s.getId())))
                    throw new BusinessRuleException("Retour déjà demandé pour ce colis");
            }
        }

        String returnCode = generateUniqueTrackingCode();
        ClientDto returnClient = null;
        try {
            returnClient = clientIntegrationService != null
                    ? clientIntegrationService.getClientById(original.getClientId())
                    : null;
        } catch (RuntimeException ex) {
            log.debug("Client #{} indisponible lors de l'enrichissement du retour : {}", original.getClientId(), ex.getMessage());
        }
        Shipment returnShipment = Shipment.builder()
                .trackingCode(returnCode)
                .clientId(original.getClientId())
                .recipientEmail(returnClient != null ? returnClient.email() : original.getRecipientEmail())
                .originAddress(original.getDestinationAddress())
                .destinationAddress(original.getOriginAddress())
                .priority(original.getPriority())
                .status(ShipmentStatus.CREATED)
                .estimatedDelivery(LocalDate.now().plusDays(original.getPriority() == Priority.EXPRESS ? 2 : 5))
                .paymentMode(PaymentMode.PREPAID)
                .paymentStatus(PaymentStatus.UNPAID)
                .shippingFeeStatus(PaymentStatus.UNPAID)
                .codStatus(PaymentStatus.NOT_APPLICABLE)
                .feeExempt(true)
                .codFeeAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .totalBillableWeightKg(selected.stream().map(p -> p.getBillableWeightKg() != null
                        ? p.getBillableWeightKg() : BigDecimal.valueOf(p.getWeightKg())).reduce(BigDecimal.ZERO, BigDecimal::add))
                .build();
        if (returnClient != null) {
            returnClient.positionFor(original.getOriginAddress()).ifPresent(address -> {
                returnShipment.setDeliveryLat(address.latitude());
                returnShipment.setDeliveryLng(address.longitude());
            });
        }

        for (Parcel origParcel : selected) {
            Parcel copy = Parcel.builder()
                    .returnedFromParcelId(origParcel.getId())
                    .weightKg(origParcel.getWeightKg())
                    .volumeM3(origParcel.getVolumeM3())
                    .fragile(origParcel.isFragile())
                    .lengthCm(origParcel.getLengthCm())
                    .widthCm(origParcel.getWidthCm())
                    .heightCm(origParcel.getHeightCm())
                    .volumetricDivisor(origParcel.getVolumetricDivisor())
                    .volumetricWeightKg(origParcel.getVolumetricWeightKg())
                    .billableWeightKg(origParcel.getBillableWeightKg())
                    .build();
            returnShipment.addParcel(copy);
        }

        Shipment savedReturn = shipmentRepository.save(returnShipment);
        recordStatusHistory(savedReturn.getId(), null, ShipmentStatus.CREATED, "RMA_RETURN_CREATED",
                "rma:" + original.getTrackingCode(), LocalDateTime.now());
        enqueueOutboxEvent(savedReturn, null, ShipmentStatus.CREATED,
                RabbitMQConfig.ROUTING_KEY_CREATED,
                "Expédition retour RMA " + savedReturn.getTrackingCode() + " créée pour " + original.getTrackingCode());

        ReturnRequest rma = ReturnRequest.builder()
                .originalShipmentId(originalShipmentId)
                .returnShipmentId(savedReturn.getId())
                .reason(reason.trim())
                .status(ReturnStatus.REQUESTED)
                .createdAt(LocalDateTime.now())
                .build();
        ReturnRequest savedRma = returnRequestRepository.save(rma);

        return new ReturnRequestResponse(
                savedRma.getId(),
                savedRma.getOriginalShipmentId(),
                savedRma.getReturnShipmentId(),
                savedReturn.getTrackingCode(),
                savedRma.getReason(),
                savedRma.getStatus(),
                savedRma.getCreatedAt()
        );
    }

    @Override
    @Transactional
    public ReturnRequestResponse approveReturnRequest(Long returnId) {
        ReturnRequestResponse res = transitionReturnRequest(returnId, ReturnStatus.REQUESTED, ReturnStatus.APPROVED);
        Shipment returnShipment = findShipmentOrThrow(res.returnShipmentId());
        if (!returnShipment.isFeeExempt()) {
            returnShipment.setFeeExempt(true);
            shipmentRepository.save(returnShipment);
        }
        return res;
    }

    @Override
    @Transactional
    public ReturnRequestResponse rejectReturnRequest(Long returnId, String reason) {
        ReturnRequest rma = returnRequestRepository.findById(returnId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de retour introuvable : id=" + returnId));
        if (rma.getStatus() != ReturnStatus.REQUESTED) {
            throw new BusinessRuleException(
                    "Transition RMA invalide : " + rma.getStatus() + " -> REJECTED (attendu : REQUESTED)");
        }
        String cleanedReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Demande rejetée par l'administrateur";
        rma.setStatus(ReturnStatus.REJECTED);
        rma.setRejectionReason(cleanedReason);
        ReturnRequest saved = returnRequestRepository.save(rma);

        Shipment returnShipment = findShipmentOrThrow(saved.getReturnShipmentId());
        if (returnShipment.getStatus() == ShipmentStatus.CREATED || returnShipment.getStatus() == ShipmentStatus.ASSIGNED) {
            returnShipment.setStatus(ShipmentStatus.CANCELLED);
            if (returnShipment.getParcels() != null) {
                returnShipment.getParcels().forEach(p -> p.setReturnedFromParcelId(null));
            }
            shipmentRepository.save(returnShipment);
            recordStatusHistory(returnShipment.getId(), ShipmentStatus.CREATED, ShipmentStatus.CANCELLED,
                    "RMA_REJECTED", cleanedReason, LocalDateTime.now());
        }
        return new ReturnRequestResponse(
                saved.getId(),
                saved.getOriginalShipmentId(),
                saved.getReturnShipmentId(),
                returnShipment.getTrackingCode(),
                saved.getReason(),
                saved.getStatus(),
                saved.getCreatedAt(),
                saved.getRejectionReason()
        );
    }

    @Override
    @Transactional
    public ReturnRequestResponse completeReturnRequest(Long returnId) {
        return transitionReturnRequest(returnId, ReturnStatus.APPROVED, ReturnStatus.COMPLETED);
    }

    private ReturnRequestResponse transitionReturnRequest(Long returnId, ReturnStatus expected, ReturnStatus target) {
        ReturnRequest rma = returnRequestRepository.findById(returnId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de retour introuvable : id=" + returnId));
        if (rma.getStatus() != expected) {
            throw new BusinessRuleException(
                    "Transition RMA invalide : " + rma.getStatus() + " -> " + target + " (attendu : " + expected + ")");
        }
        if (target == ReturnStatus.COMPLETED && findShipmentOrThrow(rma.getReturnShipmentId()).getStatus() != ShipmentStatus.DELIVERED)
            throw new BusinessRuleException("La restitution doit être confirmée avant la clôture du retour");
        rma.setStatus(target);
        ReturnRequest saved = returnRequestRepository.save(rma);
        String returnCode = shipmentRepository.findById(saved.getReturnShipmentId())
                .map(Shipment::getTrackingCode)
                .orElse(null);
        return new ReturnRequestResponse(
                saved.getId(),
                saved.getOriginalShipmentId(),
                saved.getReturnShipmentId(),
                returnCode,
                saved.getReason(),
                saved.getStatus(),
                saved.getCreatedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReturnRequestResponse> getReturnRequests(Long originalShipmentId) {
        findShipmentOrThrow(originalShipmentId);
        return returnRequestRepository.findByOriginalShipmentIdOrderByCreatedAtDesc(originalShipmentId)
                .stream()
                .map(rma -> {
                    String returnCode = shipmentRepository.findById(rma.getReturnShipmentId())
                            .map(Shipment::getTrackingCode)
                            .orElse(null);
                    return new ReturnRequestResponse(
                            rma.getId(),
                            rma.getOriginalShipmentId(),
                            rma.getReturnShipmentId(),
                            returnCode,
                            rma.getReason(),
                            rma.getStatus(),
                            rma.getCreatedAt()
                    );
                })
                .toList();
    }

    @Override
    public BulkImportReport bulkImportCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Le fichier CSV fourni est vide.");
        }

        int totalRows = 0;
        List<String> createdCodes = new ArrayList<>();
        List<BulkImportReport.BulkImportError> errors = new ArrayList<>();

        record CsvRow(int lineNumber, String raw) {}
        List<CsvRow> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (lineNumber == 1 && trimmed.toLowerCase(Locale.ROOT).startsWith("clientid")) {
                    continue;
                }
                rows.add(new CsvRow(lineNumber, trimmed));
            }
        } catch (Exception ex) {
            throw new BusinessRuleException("Impossible de lire le fichier CSV : " + ex.getMessage());
        }

        if (rows.size() > 500) {
            throw new BusinessRuleException("Le fichier CSV dépasse la limite maximale de 500 lignes.");
        }

        org.springframework.transaction.support.TransactionTemplate txTemplate = null;
        if (transactionManager != null) {
            txTemplate = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            txTemplate.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        }

        for (CsvRow row : rows) {
            try {
                ShipmentRequest req = parseCsvLine(row.raw());
                ShipmentResponse created = txTemplate != null
                        ? txTemplate.execute(status -> createShipment(req))
                        : createShipment(req);
                if (created != null) {
                    createdCodes.add(created.trackingCode());
                }
            } catch (Exception ex) {
                errors.add(new BulkImportReport.BulkImportError(row.lineNumber(), row.raw(), ex.getMessage()));
            }
        }

        return new BulkImportReport(rows.size(), createdCodes.size(), createdCodes, errors);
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

    private ShipmentRequest parseCsvLine(String line) {
        String delimiter = line.contains(";") ? ";" : ",";
        String[] cols = line.split(delimiter, -1);
        if (cols.length < 6) {
            throw new BusinessRuleException(
                    "Colonnes insuffisantes (attendu: clientId,origin,dest,priority,weightKg,volumeM3 ou L,W,H)");
        }
        Long clientId = Long.parseLong(cols[0].trim());
        String origin = cols[1].trim();
        String destination = cols[2].trim();
        if (origin.isBlank() || destination.isBlank()) {
            throw new BusinessRuleException("Les adresses d'origine et de destination sont obligatoires.");
        }
        Priority priority = Priority.valueOf(cols[3].trim().toUpperCase(Locale.ROOT));
        double weightKg = Double.parseDouble(cols[4].trim());
        if (weightKg <= 0) {
            throw new BusinessRuleException("Le poids doit être positif.");
        }

        ParcelRequest parcel;
        PaymentMode paymentMode = PaymentMode.PREPAID;
        BigDecimal codAmount = null;

        if (cols.length >= 8 && !cols[6].trim().isEmpty() && !cols[7].trim().isEmpty()) {
            BigDecimal length = new BigDecimal(cols[5].trim());
            BigDecimal width = new BigDecimal(cols[6].trim());
            BigDecimal height = new BigDecimal(cols[7].trim());
            boolean fragile = cols.length > 8 && Boolean.parseBoolean(cols[8].trim());
            if (cols.length > 9 && !cols[9].trim().isBlank()) {
                paymentMode = PaymentMode.valueOf(cols[9].trim().toUpperCase(Locale.ROOT));
            }
            if (cols.length > 10 && !cols[10].trim().isBlank()) {
                codAmount = new BigDecimal(cols[10].trim());
            }
            parcel = new ParcelRequest(weightKg, null, fragile, length, width, height, 5000);
        } else {
            double volumeM3 = Double.parseDouble(cols[5].trim());
            boolean fragile = cols.length > 6 && Boolean.parseBoolean(cols[6].trim());
            parcel = new ParcelRequest(weightKg, volumeM3, fragile);
        }

        return new ShipmentRequest(clientId, origin, destination, priority, null, List.of(parcel), paymentMode, codAmount);
    }

    private BigDecimal computeCodFee(BigDecimal codAmount) {
        BigDecimal calculated = codAmount.multiply(COD_FEE_RATE).setScale(2, RoundingMode.HALF_UP);
        return calculated.max(COD_MIN_FEE);
    }

    private ClientDto validateClient(Long clientId) {
        ClientDto client = clientIntegrationService.getClientById(clientId);
        if (client == null || !client.active()) {
            throw new ClientValidationException("Le client #" + clientId + " est introuvable ou inactif.");
        }
        return client;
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
                LocalDateTime.now(), shipment.getShippingPrice()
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

    @Override
    @Transactional(readOnly = true)
    public boolean isAssignedToDriver(Long shipmentId, Long driverUserId) {
        if (shipmentId == null || driverUserId == null) {
            return false;
        }
        return shipmentRepository.findById(shipmentId)
                .map(s -> driverUserId.equals(s.getDriverUserId()))
                .orElse(false);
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
        map.put(ShipmentStatus.ASSIGNED, EnumSet.of(
                ShipmentStatus.CREATED, ShipmentStatus.AT_HUB,
                ShipmentStatus.PICKED_UP, ShipmentStatus.FAILED, ShipmentStatus.RETURN_IN_PROGRESS, ShipmentStatus.CANCELLED));
        map.put(ShipmentStatus.PICKED_UP, EnumSet.of(
                ShipmentStatus.IN_TRANSIT, ShipmentStatus.DELAYED, ShipmentStatus.FAILED, ShipmentStatus.RETURN_IN_PROGRESS));
        map.put(ShipmentStatus.IN_TRANSIT, EnumSet.of(
                ShipmentStatus.AT_HUB, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELAYED,
                ShipmentStatus.FAILED, ShipmentStatus.RETURN_IN_PROGRESS));
        map.put(ShipmentStatus.AT_HUB, EnumSet.of(ShipmentStatus.ASSIGNED,
                ShipmentStatus.IN_TRANSIT, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELAYED,
                ShipmentStatus.FAILED, ShipmentStatus.RETURN_IN_PROGRESS));
        map.put(ShipmentStatus.OUT_FOR_DELIVERY, EnumSet.of(
                ShipmentStatus.DELIVERED, ShipmentStatus.DELAYED, ShipmentStatus.FAILED, ShipmentStatus.RETURN_IN_PROGRESS));
        map.put(ShipmentStatus.DELAYED, EnumSet.of(
                ShipmentStatus.IN_TRANSIT, ShipmentStatus.AT_HUB, ShipmentStatus.OUT_FOR_DELIVERY,
                ShipmentStatus.DELIVERED, ShipmentStatus.FAILED, ShipmentStatus.RETURN_IN_PROGRESS));
        map.put(ShipmentStatus.FAILED, EnumSet.of(
                ShipmentStatus.ASSIGNED, ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.RETURN_IN_PROGRESS));
        map.put(ShipmentStatus.RETURN_IN_PROGRESS, EnumSet.of(ShipmentStatus.RETURNED));
        map.put(ShipmentStatus.RETURNED, EnumSet.noneOf(ShipmentStatus.class));
        map.put(ShipmentStatus.DELIVERED, EnumSet.noneOf(ShipmentStatus.class));
        map.put(ShipmentStatus.CANCELLED, EnumSet.noneOf(ShipmentStatus.class));
        map.put(ShipmentStatus.LOST, EnumSet.noneOf(ShipmentStatus.class));
        return Collections.unmodifiableMap(map);
    }

    @Override
    @Transactional
    public ShipmentResponse markLost(Long id) {
        Shipment shipment = findShipmentOrThrow(id);
        if (shipment.getStatus() == ShipmentStatus.DELIVERED
                || shipment.getStatus() == ShipmentStatus.RETURNED
                || shipment.getStatus() == ShipmentStatus.CANCELLED
                || shipment.getStatus() == ShipmentStatus.LOST) {
            throw new BusinessRuleException("Impossible de déclarer perdue une expédition au statut " + shipment.getStatus());
        }
        boolean hasLostAnomaly = shipment.getParcels() != null
                && shipment.getParcels().stream().anyMatch(p -> "LOST".equals(p.getAnomaly()));
        if (!hasLostAnomaly) {
            throw new BusinessRuleException("Un colis doit d'abord être scanné avec l'anomalie LOST.");
        }
        ShipmentStatus previous = shipment.getStatus();
        shipment.setStatus(ShipmentStatus.LOST);
        Shipment saved = shipmentRepository.save(shipment);
        recordStatusHistory(saved.getId(), previous, ShipmentStatus.LOST, "PARCEL_LOST", null, LocalDateTime.now());
        enqueueOutboxEvent(saved, previous, ShipmentStatus.LOST,
                RabbitMQConfig.ROUTING_KEY_LOST,
                "Expédition " + saved.getTrackingCode() + " déclarée perdue.");
        return shipmentMapper.toResponse(saved);
    }
}
