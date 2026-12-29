package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.*;
import com.smartlogistics.driver.controller.DispatchController.*;
import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.repository.*;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@lombok.extern.slf4j.Slf4j
@Service
@RequiredArgsConstructor
public class DispatchService {
    private final EntityManager em;
    private final AssignmentServiceImpl eligibility;
    private final AssignmentRepository assignments;
    private final VehicleIntegrationService vehicles;
    private final ShipmentFeignClient shipments;
    private final DeliveryAttemptRepository attempts;

    @Transactional
    public Result create(Request request) {
        var ids = request.shipmentIds();
        if (new HashSet<>(ids).size() != ids.size()) throw new BusinessRuleException("Expedition en double");
        Driver driver = em.find(Driver.class, request.driverId(), LockModeType.PESSIMISTIC_WRITE);
        if (driver == null) throw new BusinessRuleException("Chauffeur inconnu");
        eligibility.validateDriverEligibility(driver, null);
        VehicleDto vehicle = eligibility.eligibleVehicle(driver, request.vehicleId());
        if (assignments.existsByVehicleIdAndStatus(request.vehicleId(), AssignmentStatus.ACTIVE)
                || assignments.existsByDriverIdAndStatus(driver.getId(), AssignmentStatus.ACTIVE))
            throw new BusinessRuleException("Ressource deja reservee");
        List<ShipmentDto> selectedShipments = ids.stream().map(shipments::getShipmentById).toList();
        for (ShipmentDto sh : selectedShipments) {
            if ((sh.paymentMode() == null || "PREPAID".equalsIgnoreCase(sh.paymentMode()))
                    && "UNPAID".equalsIgnoreCase(sh.paymentStatus())) {
                throw new BusinessRuleException("Expédition PREPAID non payée #" + sh.id() + " : règlement requis avant affectation.");
            }
        }
        var load = capacity(vehicle, selectedShipments);
        String destination = request.destinationHub() == null || request.destinationHub().isBlank()
                ? null : request.destinationHub().trim();
        if (request.originHub().trim().equals(destination)) throw new BusinessRuleException("Centres identiques");
        RoutePlan plan = RoutePlan.builder().driverId(driver.getId()).vehicleId(vehicle.id())
                .originHub(request.originHub().trim()).destinationHub(destination).status(RoutePlanStatus.DISPATCHED).build();
        em.persist(plan);
        for (Long id : ids) {
            if (assignments.existsByShipmentIdAndStatus(id, AssignmentStatus.ACTIVE))
                throw new BusinessRuleException("Expedition deja affectee #" + id);
            em.persist(Assignment.builder().driverId(driver.getId()).vehicleId(vehicle.id()).shipmentId(id)
                    .routePlanId(plan.getId()).originHub(plan.getOriginHub())
                    .destinationHub(destination).status(AssignmentStatus.ACTIVE).notes(request.notes())
                    .attemptCount(attempts.countByShipmentId(id)).assignedAt(Instant.now()).build());
        }
        driver.setStatus(DriverStatus.ON_DELIVERY);
        em.flush();
        vehicles.updateVehicleStatus(vehicle.id(), "IN_USE");
        try {
            syncManifest(plan, driver, ids);
        } catch (feign.FeignException failure) {
            if (failure.status() >= 400 && failure.status() < 500) {
                vehicles.updateVehicleStatus(vehicle.id(), "AVAILABLE");
                throw failure;
            }
            // A timeout may follow a committed manifest. Keep resources reserved until replay.
            plan.setManifestPending(true);
            log.warn("Réservation à réconcilier, tournée {}", plan.getId());
        }
        return new Result(plan.getId(), load.weightKg(), load.volumeM3());
    }

    private void syncManifest(RoutePlan plan, Driver driver, List<Long> ids) {
        shipments.reserve(new ShipmentFeignClient.Manifest(plan.getId(), driver.getUserId(), ids,
                plan.getOriginHub(), plan.getDestinationHub()));
        plan.setManifestPending(false);
    }

    @Transactional
    public Result rescue(Long planId, Rescue request) {
        RoutePlan plan = em.find(RoutePlan.class, planId, LockModeType.PESSIMISTIC_WRITE);
        if (plan == null || plan.getStatus() != RoutePlanStatus.DISPATCHED || Boolean.TRUE.equals(plan.getManifestPending())
                || plan.getVehicleAwaitingMaintenance() != null)
            throw new BusinessRuleException("Tournée indisponible pour un transfert");
        var remaining = assignments.findByRoutePlanIdAndStatusOrderById(planId, AssignmentStatus.ACTIVE);
        if (remaining.isEmpty()) throw new BusinessRuleException("Aucune mission active");
        Driver old = em.find(Driver.class, plan.getDriverId(), LockModeType.PESSIMISTIC_WRITE);
        Driver next = em.find(Driver.class, request.driverId(), LockModeType.PESSIMISTIC_WRITE);
        if (next == null || next.getUserId() == null || old.getUserId() == null || old.getUserId().equals(next.getUserId()))
            throw new BusinessRuleException("Deux chauffeurs distincts avec comptes liés sont nécessaires");
        eligibility.validateDriverEligibility(next, null);
        if (assignments.existsByDriverIdAndStatus(next.getId(), AssignmentStatus.ACTIVE)
                || assignments.existsByVehicleIdAndStatus(request.vehicleId(), AssignmentStatus.ACTIVE))
            throw new BusinessRuleException("Ressource déjà occupée");
        var vehicle = eligibility.eligibleVehicle(next, request.vehicleId());
        var ids = remaining.stream().map(Assignment::getShipmentId).toList();
        var load = capacity(vehicle, ids.stream().map(shipments::getShipmentById).toList());
        for (Assignment mission : remaining) {
            if (em.createQuery("select count(p) from DeliveryProof p where p.assignmentId=:id", Long.class)
                    .setParameter("id", mission.getId()).getSingleResult() > 0)
                throw new BusinessRuleException("Vérifiez la preuve existante de la mission " + mission.getId());
            mission.setDriverId(next.getId());
            mission.setVehicleId(vehicle.id());
            mission.setOtpHash(null);
            mission.setOtpExpiresAt(null);
            mission.setOtpAttempts(0);
        }
        old.setStatus(DriverStatus.AVAILABLE);
        next.setStatus(DriverStatus.ON_DELIVERY);
        plan.setVehicleAwaitingMaintenance(plan.getVehicleId());
        plan.setDriverId(next.getId());
        plan.setVehicleId(vehicle.id());
        em.flush();
        vehicles.updateVehicleStatus(vehicle.id(), "IN_USE");
        try {
            shipments.rescue(new ShipmentFeignClient.Rescue(planId, old.getUserId(), next.getUserId(), ids));
        } catch (RuntimeException failure) {
            if (failure instanceof feign.FeignException ex && (ex.status() < 0 || ex.status() >= 500)) {
                plan.setRescuePreviousUser(old.getUserId());
                log.warn("Transfert à réconcilier, tournée {}", planId);
            } else {
                vehicles.updateVehicleStatus(vehicle.id(), "AVAILABLE");
                throw failure;
            }
        }
        return new Result(planId, load.weightKg(), load.volumeM3());
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 30000)
    @Transactional
    public void reconcile() {
        var pending = em.createQuery("from RoutePlan where manifestPending=true or vehicleAwaitingMaintenance is not null", RoutePlan.class)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).setMaxResults(20).getResultList();
        for (RoutePlan plan : pending) {
            try {
                if (Boolean.TRUE.equals(plan.getManifestPending())) {
                    var ids = assignments.findByRoutePlanIdAndStatusOrderById(plan.getId(), AssignmentStatus.ACTIVE)
                            .stream().map(Assignment::getShipmentId).toList();
                    if (!ids.isEmpty()) syncManifest(plan, em.find(Driver.class, plan.getDriverId()), ids);
                }
                if (plan.getRescuePreviousUser() != null) {
                    var ids = assignments.findByRoutePlanIdAndStatusOrderById(plan.getId(), AssignmentStatus.ACTIVE)
                            .stream().map(Assignment::getShipmentId).toList();
                    shipments.rescue(new ShipmentFeignClient.Rescue(plan.getId(), plan.getRescuePreviousUser(),
                            em.find(Driver.class, plan.getDriverId()).getUserId(), ids));
                    plan.setRescuePreviousUser(null);
                }
                if (plan.getVehicleAwaitingMaintenance() != null) {
                    vehicles.updateVehicleStatus(plan.getVehicleAwaitingMaintenance(), "MAINTENANCE");
                    plan.setVehicleAwaitingMaintenance(null);
                }
            } catch (RuntimeException failure) {
                log.warn("Synchronisation à reprendre pour la tournée {}", plan.getId(), failure);
            }
        }
    }

    static Result capacity(VehicleDto vehicle, List<ShipmentDto> shipments) {
        double weight = 0, volume = 0;
        for (ShipmentDto shipment : shipments) {
            if (!positive(shipment.totalWeightKg()) || !positive(shipment.totalVolumeM3()))
                throw new BusinessRuleException("Poids ou volume manquant #" + shipment.id());
            weight += shipment.totalWeightKg();
            volume += shipment.totalVolumeM3();
        }
        if (!positive(vehicle.maxWeightKg()) || weight > vehicle.maxWeightKg() + 1e-9)
            throw new BusinessRuleException("Capacite de poids insuffisante");
        if (!positive(vehicle.maxVolumeM3()) || volume > vehicle.maxVolumeM3() + 1e-9)
            throw new BusinessRuleException("Capacite de volume insuffisante");
        return new Result(null, weight, volume);
    }

    private static boolean positive(Double n) {
        return n != null && Double.isFinite(n) && n > 0;
    }
}
