package com.smartlogistics.shipment.controller;

import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.BusinessRuleException;
import com.smartlogistics.shipment.service.ShipmentService;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static com.smartlogistics.shipment.entity.ShipmentStatus.*;

@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
@Transactional
public class ParcelOperations {
    private final EntityManager em;
    private final ShipmentService shipments;

    public record Manifest(@NotNull Long routePlanId, Long driverUserId, @NotEmpty List<@Positive Long> shipmentIds,
                           @NotBlank String originHub, String destinationHub) {}

    public record PaymentInfo(Long id, String trackingCode, Long clientId, PaymentMode paymentMode,
                              BigDecimal shippingPrice, BigDecimal codAmount,
                              PaymentStatus paymentStatus, PaymentStatus shippingFeeStatus,
                              PaymentStatus codStatus, boolean feeExempt) {}

    @GetMapping("/internal/{id}/payment-info")
    @Transactional(readOnly = true)
    public PaymentInfo paymentInfo(@PathVariable Long id) {
        Shipment s = em.find(Shipment.class, id);
        if (s == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Expédition introuvable #" + id);
        }
        PaymentStatus effective = s.getPaymentMode() == PaymentMode.COD
                ? s.effectiveCodStatus()
                : s.effectiveShippingFeeStatus();
        return new PaymentInfo(
                s.getId(),
                s.getTrackingCode(),
                s.getClientId(),
                s.getPaymentMode(),
                s.getShippingPrice(),
                s.getCodAmount(),
                effective,
                s.effectiveShippingFeeStatus(),
                s.effectiveCodStatus(),
                s.isFeeExempt()
        );
    }

    @GetMapping("/internal/{id}/recipient")
    public String recipient(@PathVariable Long id) {
        Shipment shipment = em.find(Shipment.class, id);
        if (shipment == null || shipment.getStatus() != OUT_FOR_DELIVERY)
            throw new BusinessRuleException("Livraison non démarrée");
        return shipment.getRecipientEmail();
    }

    @PostMapping("/internal/{id}/release-assignment")
    public String releaseAssignment(@PathVariable Long id) {
        Shipment shipment = em.find(Shipment.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (shipment == null) {
            throw new BusinessRuleException("Expédition introuvable #" + id);
        }
        if (shipment.getStatus() != ASSIGNED) {
            throw new BusinessRuleException("Signalez un incident ou un transfert");
        }
        boolean physicallyAtHub = shipment.getParcels() != null && shipment.getParcels().stream()
                .anyMatch(p -> (p.getCurrentHub() != null && !p.getCurrentHub().isBlank())
                        || "RECEIVE".equals(p.getLastOperation())
                        || "HUB_RECEIVE".equals(p.getLastOperation()));
        ShipmentStatus targetStatus = physicallyAtHub ? AT_HUB : CREATED;
        shipment.setDriverUserId(null);
        shipment.setRoutePlanId(null);
        shipment.setOriginHub(null);
        shipment.setDestinationHub(null);
        shipments.updateStatus(id, targetStatus);
        return targetStatus.name();
    }

    @PostMapping("/internal/manifest")
    public void reserve(@Valid @RequestBody Manifest manifest) {
        for (Long id : manifest.shipmentIds().stream().sorted().toList()) {
            Shipment shipment = em.find(Shipment.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (shipment != null && manifest.routePlanId().equals(shipment.getRoutePlanId())
                    && Objects.equals(manifest.driverUserId(), shipment.getDriverUserId())
                    && shipment.getStatus() == ASSIGNED && manifest.originHub().equals(shipment.getOriginHub())
                    && Objects.equals(manifest.destinationHub(), shipment.getDestinationHub())) continue;
            String block = shipment == null ? "Expédition inconnue" :
                    com.smartlogistics.shipment.service.DispatchRules.block(shipment, manifest.originHub(), java.time.LocalDate.now());
            if (block != null) throw new BusinessRuleException(block + " #" + id);
            if (!shipment.isFeeExempt()
                    && (shipment.getPaymentMode() == null || shipment.getPaymentMode() == PaymentMode.PREPAID)
                    && shipment.effectiveShippingFeeStatus() != PaymentStatus.PAID) {
                throw new BusinessRuleException("Expédition PREPAID non payée : paiement requis avant affectation #" + id);
            }
            shipment.setRoutePlanId(manifest.routePlanId());
            shipment.setDriverUserId(manifest.driverUserId());
            shipment.setOriginHub(manifest.originHub());
            shipment.setDestinationHub(manifest.destinationHub());
            shipments.updateStatus(id, ASSIGNED);
        }
    }

    public record Rescue(@NotNull Long planId, @NotNull Long previousUser, @NotNull Long nextUser,
                         @NotEmpty List<Long> shipments) {}

    @PostMapping("/internal/rescue")
    public void rescue(@RequestBody @Valid Rescue rescue) {
        for (Long id : rescue.shipments().stream().sorted().toList()) {
            Shipment sh = em.find(Shipment.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (sh == null || !rescue.planId().equals(sh.getRoutePlanId()))
                throw new BusinessRuleException("Tournée incompatible");
            if (rescue.nextUser().equals(sh.getDriverUserId())) continue;
            if (!rescue.previousUser().equals(sh.getDriverUserId())
                    || !Set.of(ASSIGNED, IN_TRANSIT, OUT_FOR_DELIVERY).contains(sh.getStatus())
                    || sh.getParcels().isEmpty() || sh.getParcels().stream().anyMatch(p ->
                    p.getAnomaly() != null || !rescue.previousUser().equals(p.getRescueScanDriver())))
                throw new BusinessRuleException("Scannez tous les colis restants pour le transfert de garde");
            sh.getParcels().forEach(p -> p.setRescueScanDriver(null));
            sh.setDriverUserId(rescue.nextUser());
        }
    }

    public record Scan(@NotNull UUID eventId, @NotBlank String parcelCode,
                       @NotBlank String operation, @NotBlank String hub, Long routePlanId) {}

    @PostMapping("/scans")
    public ScanEvent scan(@Valid @RequestBody Scan input, @RequestHeader("X-User-Id") Long actor,
                          @RequestHeader("X-User-Role") String role) {
        if (!"ADMIN".equals(role) && !("DRIVER".equals(role) && "DELIVERY_SCAN".equals(input.operation())))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Acces exploitation requis");
        String code = input.parcelCode().trim().replaceFirst("^SLP:1:", "");
        if (!code.matches("PCL-[1-9][0-9]{0,17}")) throw new BusinessRuleException("Code colis invalide");
        Long id = Long.valueOf(code.substring(4));
        Long shipmentId = em.createQuery("select p.shipment.id from Parcel p where p.id=:id", Long.class)
                .setParameter("id", id).getResultStream().findFirst()
                .orElseThrow(() -> new BusinessRuleException("Colis inconnu"));
        Shipment sh = em.find(Shipment.class, shipmentId, LockModeType.PESSIMISTIC_WRITE);
        if ("DRIVER".equals(role) && !actor.equals(sh.getDriverUserId()))
            throw new BusinessRuleException("Ce colis appartient a une autre tournee");
        ScanEvent event = em.find(ScanEvent.class, input.eventId());
        if (event != null) {
            if (id.equals(event.getParcelId()) && actor.equals(event.getOperatorId())
                    && input.operation().equals(event.getOperation()) && input.hub().equals(event.getHub())
                    && ("RECEIVE".equals(input.operation()) || Objects.equals(input.routePlanId(), event.getRoutePlanId()))) return event;
            throw new BusinessRuleException("Identifiant de scan deja utilise");
        }
        Parcel parcel = em.find(Parcel.class, id);
        String op = input.operation();
        String previous = parcel.getLastOperation();
        if (op.equals(previous)) throw new BusinessRuleException("Colis deja scanne");
        boolean receive = op.equals("RECEIVE");
        boolean adminDirectReturn = "ADMIN".equals(role)
                && sh.getStatus() == RETURN_IN_PROGRESS
                && sh.getRoutePlanId() == null
                && ("RETURN_RECEIVE".equals(op) || "RETURN_HANDOVER".equals(op));
        boolean createdIncident = sh.getStatus() == CREATED
                && sh.getRoutePlanId() == null
                && ("DAMAGED".equals(op) || "MISSING".equals(op));
        if (!receive && !adminDirectReturn && !createdIncident && (sh.getRoutePlanId() == null || !sh.getRoutePlanId().equals(input.routePlanId())))
            throw new BusinessRuleException("Mauvaise tournee");
        boolean incident = Set.of("MISSING", "DAMAGED", "LOST", "RESOLVED").contains(op);
        String expected = op.equals("HUB_RECEIVE") || (incident && sh.getDestinationHub() != null && (sh.getStatus() == IN_TRANSIT || sh.getStatus() == DELAYED))
                ? sh.getDestinationHub() : sh.getOriginHub();
        if (expected != null && !expected.equals(input.hub())) throw new BusinessRuleException("Mauvais centre");
        if (incident) {
            boolean allowedIncidentState = Set.of(ASSIGNED, IN_TRANSIT, DELAYED, OUT_FOR_DELIVERY, AT_HUB, RETURN_IN_PROGRESS).contains(sh.getStatus())
                    || (sh.getStatus() == CREATED && ("DAMAGED".equals(op) || "MISSING".equals(op)));
            if (!allowedIncidentState)
                throw new BusinessRuleException("Écart impossible à cette étape");
            if ("RESOLVED".equals(op) && parcel.getAnomaly() == null)
                throw new BusinessRuleException("Aucun écart en cours");
            parcel.setAnomaly("RESOLVED".equals(op) ? null : op);
            parcel.setRescueScanDriver(null);
        } else if ("RESCUE".equals(op)) {
            if (sh.getDriverUserId() == null || !Set.of(ASSIGNED, IN_TRANSIT, DELAYED, OUT_FOR_DELIVERY).contains(sh.getStatus())
                    || parcel.getAnomaly() != null)
                throw new BusinessRuleException("Transfert de garde impossible");
            parcel.setRescueScanDriver(sh.getDriverUserId());
        } else {
            if (sh.getParcels().stream().anyMatch(p -> p.getAnomaly() != null))
                throw new BusinessRuleException("Résolvez les écarts avant de poursuivre");
            parcel.setRescueScanDriver(null);
            boolean inTransitLike = sh.getStatus() == IN_TRANSIT || sh.getStatus() == DELAYED;
            boolean allowed = switch (op) {
                case "RECEIVE" -> (previous == null && (sh.getStatus() == CREATED || sh.getStatus() == ASSIGNED))
                        || (sh.getStatus() == FAILED && "DELIVERY_SCAN".equals(previous));
                case "RETURN_RECEIVE" -> sh.getStatus() == RETURN_IN_PROGRESS;
                case "RETURN_HANDOVER" -> sh.getStatus() == RETURN_IN_PROGRESS && "RETURN_RECEIVE".equals(previous);
                case "LOAD" -> sh.getStatus() == ASSIGNED && ("RECEIVE".equals(previous) || "HUB_RECEIVE".equals(previous));
                case "HUB_RECEIVE" -> sh.getDestinationHub() != null && inTransitLike && "LOAD".equals(previous);
                case "DELIVERY_SCAN" -> sh.getDestinationHub() == null && inTransitLike && "LOAD".equals(previous);
                default -> false;
            };
            if (!allowed) throw new BusinessRuleException("Operation incompatible avec l'etape du colis");
            parcel.setLastOperation(op);
            parcel.setCurrentHub(input.hub());
            if (sh.getParcels().stream().allMatch(p -> op.equals(p.getLastOperation()))) {
                if (op.equals("LOAD")) {
                    shipments.updateStatus(shipmentId, PICKED_UP);
                    shipments.updateStatus(shipmentId, IN_TRANSIT);
                } else if (op.equals("RETURN_HANDOVER")) shipments.updateStatus(shipmentId, RETURNED);
                else if (op.equals("HUB_RECEIVE")) shipments.updateStatus(shipmentId, AT_HUB);
                else if (op.equals("DELIVERY_SCAN")) shipments.updateStatus(shipmentId, OUT_FOR_DELIVERY);
            }
        }
        event = new ScanEvent();
        event.setEventId(input.eventId());
        event.setParcelId(id);
        event.setShipmentId(shipmentId);
        event.setRoutePlanId(sh.getRoutePlanId());
        event.setOperation(op);
        event.setHub(input.hub());
        event.setOperatorId(actor);
        event.setScannedAt(Instant.now());
        em.persist(event);
        return event;
    }

    @GetMapping("/scans/{parcelId}")
    public List<ScanEvent> history(@PathVariable Long parcelId, @RequestHeader("X-User-Role") String role) {
        if (!"ADMIN".equals(role))
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Acces exploitation requis");
        return em.createQuery("from ScanEvent where parcelId=:id order by scannedAt desc", ScanEvent.class)
                .setParameter("id", parcelId).getResultList();
    }
}
