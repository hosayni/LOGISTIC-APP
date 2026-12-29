package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.ShipmentFeignClient;
import com.smartlogistics.driver.client.ShipmentFeignClient.Candidate;
import com.smartlogistics.driver.client.VehicleIntegrationService;
import com.smartlogistics.driver.dto.VehicleDto;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class BatchPlanner {
    private final HubDirectory hubs;
    private final DriverRepository drivers;
    private final AssignmentRepository assignments;
    private final VehicleIntegrationService vehicles;
    private final ShipmentFeignClient shipments;

    public record Input(@NotBlank @Size(max=50) String originHub, @Size(max=50) String destinationHub,
                        @NotEmpty List<@NotNull @Positive Long> shipmentIds,
                        @Min(1) @Max(500) int maxStops) {
        String destination() {
            return destinationHub == null || destinationHub.isBlank() ? null : destinationHub.trim();
        }
    }
    public record Proposed(Long driverId, Long vehicleId, List<Long> shipmentIds, double weightKg, double volumeM3) {}
    public record Exclusion(Long shipmentId, String reason) {}
    public record Preview(List<Proposed> routes, List<Exclusion> excluded, List<Long> driverIds, List<Long> vehicleIds) {}

    // A preview never reserves a resource. DispatchService revalidates each confirmed route.
    public Preview preview(Input input) {
        if (input.shipmentIds().size() != new HashSet<>(input.shipmentIds()).size())
            throw new BusinessRuleException("Expédition en double");
        hubs.requireKnown(input.originHub());
        if (input.destination() != null) {
            hubs.requireKnown(input.destination());
            if (input.destination().equals(input.originHub())) throw new BusinessRuleException("Centres identiques");
        }

        Set<Long> busyDrivers = new HashSet<>(), busyVehicles = new HashSet<>(), busyShipments = new HashSet<>();
        for (Assignment a : assignments.findByStatus(AssignmentStatus.ACTIVE)) {
            busyDrivers.add(a.getDriverId());
            busyVehicles.add(a.getVehicleId());
            busyShipments.add(a.getShipmentId());
        }
        var staff = drivers.findByStatus(DriverStatus.AVAILABLE).stream()
                .filter(d -> !busyDrivers.contains(d.getId()) && d.getUserId() != null && !d.isLicenseExpired()
                        && d.getRemainingDrivingMinutes() > 0).toList();
        var fleet = vehicles.getAvailableVehicles().stream()
                .filter(v -> v.isAvailable() && !busyVehicles.contains(v.id())
                        && DispatchService.matchesMode(v.type(), input.destination()))
                .filter(v -> {
                    var docs = vehicles.getVehicleComplianceStatus(v.id());
                    return docs != null && docs.compliant();
                }).toList();
        return distribute(input, shipments.selected(input.shipmentIds()), busyShipments, staff, fleet);
    }

    static Preview distribute(Input input, List<Candidate> rows, Set<Long> busy, List<Driver> staff, List<VehicleDto> fleet) {
        Map<Long, Candidate> indexed = new HashMap<>();
        rows.forEach(s -> indexed.put(s.id(), s));
        var excluded = new ArrayList<Exclusion>();
        var todo = new ArrayList<Candidate>();
        for (Long id : input.shipmentIds()) {
            var row = indexed.get(id);
            String reason = busy.contains(id) ? "Déjà affectée" : blocked(row, input.originHub());
            if (reason != null) excluded.add(new Exclusion(id, reason));
            else todo.add(row);
        }

        // Start with priority consignments and then the heaviest loads. Prefer a driver
        // with fewer compatible vehicles so that versatile licences remain available.
        todo.sort(Comparator.comparing(BatchPlanner::standard)
                .thenComparing(Candidate::totalWeightKg, Comparator.reverseOrder()).thenComparing(Candidate::id));
        var pool = new ArrayList<>(staff);
        var vehicles = new ArrayList<>(fleet);
        vehicles.sort(Comparator.comparing(VehicleDto::maxWeightKg, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(VehicleDto::maxVolumeM3, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(VehicleDto::id));
        var routes = new ArrayList<Proposed>();
        while (!todo.isEmpty()) {
            Candidate first = todo.remove(0);
            VehicleDto vehicle = vehicles.stream().filter(v -> fits(v, first.totalWeightKg(), first.totalVolumeM3()))
                    .filter(v -> pool.stream().anyMatch(d -> d.canDriveVehicleType(v.type()))).findFirst().orElse(null);
            if (vehicle == null) {
                boolean fitsFleet = fleet.stream().anyMatch(v -> fits(v, first.totalWeightKg(), first.totalVolumeM3()));
                String reason = fleet.isEmpty() ? "Aucun véhicule disponible avec conformité vérifiée"
                        : !fitsFleet ? "Poids ou volume supérieur aux capacités disponibles"
                        : "Aucun binôme compatible restant";
                excluded.add(new Exclusion(first.id(), reason));
                continue;
            }
            Driver driver = pool.stream().filter(d -> d.canDriveVehicleType(vehicle.type()))
                    .min(Comparator.comparingLong((Driver d) -> vehicles.stream()
                                    .filter(v -> d.canDriveVehicleType(v.type())).count())
                            .thenComparing(Comparator.comparingInt(Driver::getRemainingDrivingMinutes).reversed())
                            .thenComparing(Driver::getId)).orElseThrow();
            pool.removeIf(d -> Objects.equals(d.getUserId(), driver.getUserId()));
            vehicles.remove(vehicle);
            var ids = new ArrayList<Long>();
            double weight = 0, volume = 0;
            Candidate current = first;
            while (current != null) {
                ids.add(current.id());
                weight += current.totalWeightKg();
                volume += current.totalVolumeM3();
                if (ids.size() == input.maxStops()) break;
                Candidate next = null;
                for (Candidate option : todo) {
                    if (next != null && standard(option) != standard(next)) break;
                    if (fits(vehicle, weight + option.totalWeightKg(), volume + option.totalVolumeM3())
                            && (next == null || (input.destination() == null && distance(current, option) < distance(current, next))))
                        next = option;
                }
                if (next != null) todo.remove(next);
                current = next;
            }
            routes.add(new Proposed(driver.getId(), vehicle.id(), ids, weight, volume));
        }
        return new Preview(routes, excluded, staff.stream().map(Driver::getId).toList(),
                fleet.stream().map(VehicleDto::id).toList());
    }

    static String blocked(Candidate row, String origin) {
        if (row == null) return "Expédition indisponible ou retour non approuvé";
        if (row.blocked() != null) return row.blocked();
        if (row.hub() != null && !origin.equals(row.hub())) return "Autre dépôt · " + row.hub();
        if (!DispatchService.positive(row.totalWeightKg()) || !DispatchService.positive(row.totalVolumeM3()))
            return "Poids ou volume manquant";
        return null;
    }

    private static boolean standard(Candidate row) {
        return !"EXPRESS".equals(row.priority());
    }

    private static boolean fits(VehicleDto vehicle, double kg, double volume) {
        return DispatchService.positive(vehicle.maxWeightKg()) && DispatchService.positive(vehicle.maxVolumeM3())
                && kg <= vehicle.maxWeightKg() + 1e-9 && volume <= vehicle.maxVolumeM3() + 1e-9;
    }

    // Squared local distance for ordering only, never used for billing.
    private static double distance(Candidate a, Candidate b) {
        if (a.deliveryLat() == null || a.deliveryLng() == null || b.deliveryLat() == null || b.deliveryLng() == null)
            return Double.POSITIVE_INFINITY;
        double x = (a.deliveryLng() - b.deliveryLng()) * Math.cos(Math.toRadians(a.deliveryLat()));
        double y = a.deliveryLat() - b.deliveryLat();
        return x*x + y*y;
    }
}
