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

    @PostMapping("/internal/manifest")
    public void reserve(@Valid @RequestBody Manifest manifest) {
        for (Long id : manifest.shipmentIds().stream().sorted().toList()) {
            Shipment shipment = em.find(Shipment.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (shipment == null || !Set.of(CREATED, FAILED, AT_HUB).contains(shipment.getStatus())
                    || shipment.getParcels().isEmpty())
                throw new BusinessRuleException("Expedition indisponible #" + id);
            for (Parcel parcel : shipment.getParcels()) {
                if (parcel.getCurrentHub() != null && !manifest.originHub().equals(parcel.getCurrentHub()))
                    throw new BusinessRuleException("Mauvais centre pour PCL-" + parcel.getId());
                if (shipment.getStatus() == FAILED) parcel.setLastOperation(null);
            }
            shipment.setRoutePlanId(manifest.routePlanId());
            shipment.setDriverUserId(manifest.driverUserId());
            shipment.setOriginHub(manifest.originHub());
            shipment.setDestinationHub(manifest.destinationHub());
            shipments.updateStatus(id, ASSIGNED);
        }
    }

    public record Scan(@NotNull UUID eventId, @NotBlank String parcelCode,
                       @NotBlank String operation, @NotBlank String hub, Long routePlanId) {}

    @PostMapping("/scans")
    public ScanEvent scan(@Valid @RequestBody Scan input, @RequestHeader("X-User-Id") Long actor,
                          @RequestHeader("X-User-Role") String role) {
        if (!"ADMIN".equals(role) && !("DRIVER".equals(role) && "DELIVERY_SCAN".equals(input.operation()))) throw new BusinessRuleException("Acces exploitation requis");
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
                    && Objects.equals(input.routePlanId(), event.getRoutePlanId())) return event;
            throw new BusinessRuleException("Identifiant de scan deja utilise");
        }
        Parcel parcel = em.find(Parcel.class, id);
        String op = input.operation();
        String previous = parcel.getLastOperation();
        if (op.equals(previous)) throw new BusinessRuleException("Colis deja scanne");
        boolean receive = op.equals("RECEIVE");
        if (!receive && (sh.getRoutePlanId() == null || !sh.getRoutePlanId().equals(input.routePlanId())))
            throw new BusinessRuleException("Mauvaise tournee");
        String expected = op.equals("HUB_RECEIVE") ? sh.getDestinationHub() : sh.getOriginHub();
        if (expected != null && !expected.equals(input.hub())) throw new BusinessRuleException("Mauvais centre");
        boolean allowed = switch (op) {
            case "RECEIVE" -> previous == null && (sh.getStatus() == CREATED || sh.getStatus() == ASSIGNED);
            case "LOAD" -> sh.getStatus() == ASSIGNED && ("RECEIVE".equals(previous) || "HUB_RECEIVE".equals(previous));
            case "HUB_RECEIVE" -> sh.getDestinationHub() != null && sh.getStatus() == IN_TRANSIT && "LOAD".equals(previous);
            case "DELIVERY_SCAN" -> sh.getDestinationHub() == null && sh.getStatus() == IN_TRANSIT && "LOAD".equals(previous);
            default -> false;
        };
        if (!allowed) throw new BusinessRuleException("Operation incompatible avec l'etape du colis");
        parcel.setLastOperation(op);
        parcel.setCurrentHub(input.hub());
        if (sh.getParcels().stream().allMatch(p -> op.equals(p.getLastOperation()))) {
            if (op.equals("LOAD")) {
                shipments.updateStatus(shipmentId, PICKED_UP);
                shipments.updateStatus(shipmentId, IN_TRANSIT);
            } else if (op.equals("HUB_RECEIVE")) shipments.updateStatus(shipmentId, AT_HUB);
            else if (op.equals("DELIVERY_SCAN")) shipments.updateStatus(shipmentId, OUT_FOR_DELIVERY);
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
        if (!"ADMIN".equals(role)) throw new BusinessRuleException("Acces exploitation requis");
        return em.createQuery("from ScanEvent where parcelId=:id order by scannedAt desc", ScanEvent.class)
                .setParameter("id", parcelId).getResultList();
    }
}
