package com.smartlogistics.shipment.controller;

import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.BusinessRuleException;
import com.smartlogistics.shipment.mapper.ShipmentMapper;
import com.smartlogistics.shipment.service.DispatchRules;
import com.smartlogistics.shipment.service.ShipmentService;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequiredArgsConstructor
@Transactional
@RequestMapping("/api/shipments")
public class PlanningController {
    private final EntityManager em;
    private final ShipmentMapper mapper;
    private final ShipmentService shipments;

    public record Candidate(Long id, String trackingCode, String destinationAddress, Priority priority,
                            ShipmentStatus status, Double totalWeightKg, Double totalVolumeM3,
                            String hub, String blocked, String reviewReason, LocalDate retryOn,
                            Double deliveryLat, Double deliveryLng, PaymentMode paymentMode,
                            PaymentStatus paymentStatus, PaymentStatus shippingFeeStatus, PaymentStatus codStatus,
                            boolean feeExempt) {
        public Candidate(Long id, String trackingCode, String destinationAddress, Priority priority,
                         ShipmentStatus status, Double totalWeightKg, Double totalVolumeM3,
                         String hub, String blocked, String reviewReason, LocalDate retryOn,
                         Double deliveryLat, Double deliveryLng, PaymentMode paymentMode,
                         PaymentStatus paymentStatus, PaymentStatus shippingFeeStatus, PaymentStatus codStatus) {
            this(id, trackingCode, destinationAddress, priority, status, totalWeightKg, totalVolumeM3,
                    hub, blocked, reviewReason, retryOn, deliveryLat, deliveryLng, paymentMode,
                    paymentStatus, shippingFeeStatus, codStatus, false);
        }

        public Candidate(Long id, String trackingCode, String destinationAddress, Priority priority,
                         ShipmentStatus status, Double totalWeightKg, Double totalVolumeM3,
                         String hub, String blocked, String reviewReason, LocalDate retryOn,
                         Double deliveryLat, Double deliveryLng, PaymentMode paymentMode, PaymentStatus paymentStatus) {
            this(id, trackingCode, destinationAddress, priority, status, totalWeightKg, totalVolumeM3,
                    hub, blocked, reviewReason, retryOn, deliveryLat, deliveryLng, paymentMode, paymentStatus,
                    paymentMode == PaymentMode.COD ? PaymentStatus.UNPAID : paymentStatus,
                    paymentMode == PaymentMode.COD ? paymentStatus : PaymentStatus.NOT_APPLICABLE, false);
        }
    }

    @GetMapping("/planning")
    @Transactional(readOnly = true)
    public List<Candidate> candidates(@RequestHeader("X-User-Role") String role) {
        admin(role);
        return loadCandidates(null);
    }

    // Service-to-service only. The gateway never exposes /internal to users.
    @PostMapping("/internal/planning")
    @Transactional(readOnly=true)
    public List<Candidate> selected(@RequestBody @NotEmpty List<@Positive Long> ids) {
        if (ids.isEmpty()) return List.of();
        return loadCandidates(ids);
    }

    private List<Candidate> loadCandidates(List<Long> ids) {
        String filter = ids == null ? "" : " and s.id in :ids ";
        var query = em.createQuery("""
                select distinct s from Shipment s left join fetch s.parcels
                where s.status in :states and not exists
                  (select r.id from ReturnRequest r where r.returnShipmentId=s.id and r.status=:pending)
                """ + filter + " order by s.createdAt, s.id", Shipment.class)
                .setParameter("states", List.of(ShipmentStatus.CREATED, ShipmentStatus.AT_HUB, ShipmentStatus.FAILED))
                .setParameter("pending", ReturnStatus.REQUESTED);
        if (ids != null) query.setParameter("ids", ids);
        var rows = query.getResultList();
        LocalDate now = LocalDate.now();
        return rows.stream().map(s -> {
            String hub = s.getParcels().stream().map(Parcel::getCurrentHub).filter(Objects::nonNull)
                    .findFirst().orElse(null);
            var dto = mapper.toResponse(s);
            return new Candidate(s.getId(), s.getTrackingCode(), s.getDestinationAddress(), s.getPriority(),
                    s.getStatus(), dto.totalWeightKg(), dto.totalVolumeM3(), hub, DispatchRules.block(s, hub, now),
                    s.getReviewReason(), s.getRetryOn(), s.getDeliveryLat(), s.getDeliveryLng(),
                    s.getPaymentMode(),
                    s.getPaymentMode() == PaymentMode.COD ? s.effectiveCodStatus() : s.effectiveShippingFeeStatus(),
                    s.effectiveShippingFeeStatus(),
                    s.effectiveCodStatus(),
                    s.isFeeExempt());
        }).toList();
    }

    public record Position(@NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
                           @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
                           @NotBlank String address) {}

    @PutMapping("/planning/{id}/position")
    public void position(@RequestHeader("X-User-Role") String role, @PathVariable Long id,
                         @RequestBody @Valid Position input) {
        admin(role);
        Shipment s = lock(id);
        if (!s.getDestinationAddress().equals(input.address()) || DispatchRules.block(s, null, LocalDate.now()) != null)
            throw new BusinessRuleException("Expédition modifiée, actualisez la liste");
        s.setDeliveryLat(input.lat());
        s.setDeliveryLng(input.lng());
    }

    public record Review(@Size(max=255) String address, @FutureOrPresent LocalDate retryOn,
                         boolean inspected, boolean returnToSender) {}

    @PostMapping("/planning/{id}/review")
    public void review(@RequestHeader("X-User-Role") String role, @PathVariable Long id,
                       @Valid @RequestBody Review input) {
        admin(role);
        Shipment s = lock(id);
        if (s.getStatus() != ShipmentStatus.FAILED) throw new BusinessRuleException("Échec introuvable");
        if (input.returnToSender()) {
            shipments.updateStatus(id, ShipmentStatus.RETURN_IN_PROGRESS);
            return;
        }
        if (input.retryOn() == null) throw new BusinessRuleException("Date de reprise requise");
        if ("INVALID_ADDRESS".equals(s.getReviewReason())) {
            String address = input.address() == null ? "" : input.address().trim();
            if (address.isBlank() || address.equalsIgnoreCase(s.getDestinationAddress().trim()))
                throw new BusinessRuleException("Corrigez l’adresse avant la reprise");
            s.setDestinationAddress(address);
            s.setDeliveryLat(null);
            s.setDeliveryLng(null);
        }
        if ("DAMAGED".equals(s.getReviewReason()) && !input.inspected())
            throw new BusinessRuleException("Contrôle physique requis");
        s.setReviewReason(null);
        s.setRetryOn(input.retryOn());
    }

    private Shipment lock(Long id) {
        Shipment s = em.find(Shipment.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (s == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return s;
    }

    private static void admin(String role) {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
