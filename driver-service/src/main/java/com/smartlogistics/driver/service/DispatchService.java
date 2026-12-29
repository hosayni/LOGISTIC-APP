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
        var load = capacity(vehicle, ids.stream().map(shipments::getShipmentById).toList());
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
            shipments.reserve(new ShipmentFeignClient.Manifest(plan.getId(), driver.getUserId(), ids, plan.getOriginHub(), destination));
        } catch (RuntimeException failure) {
            vehicles.updateVehicleStatus(vehicle.id(), "AVAILABLE");
            throw failure;
        }
        return new Result(plan.getId(), load.weightKg(), load.volumeM3());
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
