package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.MaintenanceScheduleRequest;
import com.smartlogistics.vehicle.dto.MaintenanceScheduleResponse;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.dto.WorkOrderResponse;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.exception.ResourceNotFoundException;
import com.smartlogistics.vehicle.mapper.VehicleMapper;
import com.smartlogistics.vehicle.repository.MaintenanceScheduleRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import com.smartlogistics.vehicle.repository.WorkOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PreventiveMaintenanceServiceImpl implements PreventiveMaintenanceService {

    private static final List<WorkOrderStatus> ACTIVE_WORK_ORDER_STATUSES =
            List.of(WorkOrderStatus.OPEN, WorkOrderStatus.IN_PROGRESS);

    private final VehicleRepository vehicleRepository;
    private final MaintenanceScheduleRepository scheduleRepository;
    private final WorkOrderRepository workOrderRepository;
    private final VehicleMapper vehicleMapper;

    @Override
    @Transactional
    public VehicleResponse updateOdometer(Long vehicleId, Double newOdometerKm) {
        if (newOdometerKm == null || newOdometerKm < 0) {
            throw new BusinessRuleException("Le kilométrage doit être positif ou nul.");
        }
        Vehicle vehicle = findVehicleOrThrow(vehicleId);
        double current = vehicle.getCurrentOdometerKm() != null ? vehicle.getCurrentOdometerKm() : 0.0;
        if (newOdometerKm < current) {
            throw new BusinessRuleException(
                    String.format("Régression kilométrique interdite : %.1f km < %.1f km actuels.",
                            newOdometerKm, current)
            );
        }
        vehicle.setCurrentOdometerKm(newOdometerKm);
        Vehicle saved = vehicleRepository.save(vehicle);
        return vehicleMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public MaintenanceScheduleResponse createSchedule(MaintenanceScheduleRequest request) {
        Vehicle vehicle = findVehicleOrThrow(request.vehicleId());
        if (request.distanceIntervalKm() == null && request.dateIntervalDays() == null) {
            throw new BusinessRuleException(
                    "Au moins un intervalle (distanceIntervalKm ou dateIntervalDays) est obligatoire."
            );
        }

        MaintenanceSchedule schedule = MaintenanceSchedule.builder()
                .vehicleId(vehicle.getId())
                .taskType(request.taskType().trim())
                .distanceIntervalKm(request.distanceIntervalKm())
                .dateIntervalDays(request.dateIntervalDays())
                .lastTriggeredOdometerKm(vehicle.getCurrentOdometerKm() != null ? vehicle.getCurrentOdometerKm() : 0.0)
                .lastTriggeredDate(LocalDate.now())
                .active(request.active() == null || request.active())
                .build();

        MaintenanceSchedule saved = scheduleRepository.save(schedule);
        return toScheduleResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkOrderResponse> getWorkOrders(Long vehicleId) {
        List<WorkOrder> orders = vehicleId != null
                ? workOrderRepository.findByVehicleIdOrderByCreatedAtDesc(vehicleId)
                : workOrderRepository.findAllByOrderByCreatedAtDesc();
        return orders.stream().map(this::toWorkOrderResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleResponse> getEligibleVehicles(Double minPayloadKg, LicenseClass licenseClass, String capability) {
        String requiredCapability = capability != null && !capability.isBlank()
                ? capability.trim().toUpperCase()
                : null;

        return vehicleRepository.findByStatus(VehicleStatus.AVAILABLE)
                .stream()
                .filter(v -> {
                    if (minPayloadKg == null) {
                        return true;
                    }
                    double effectivePayload = v.getMaxPayloadKg() != null ? v.getMaxPayloadKg() : v.getMaxWeightKg();
                    return effectivePayload >= minPayloadKg;
                })
                .filter(v -> licenseClass == null || licenseClass == v.getRequiredLicenseClass())
                .filter(v -> requiredCapability == null || hasCapability(v.getCapabilities(), requiredCapability))
                .map(vehicleMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public int evaluatePreventiveMaintenance(LocalDate referenceDate) {
        List<MaintenanceSchedule> activeSchedules = scheduleRepository.findByActiveTrue();
        int createdCount = 0;

        for (MaintenanceSchedule schedule : activeSchedules) {
            Vehicle vehicle = vehicleRepository.findById(schedule.getVehicleId()).orElse(null);
            if (vehicle == null) {
                continue;
            }

            if (workOrderRepository.existsByScheduleIdAndStatusIn(schedule.getId(), ACTIVE_WORK_ORDER_STATUSES)) {
                continue;
            }

            double currentOdometer = vehicle.getCurrentOdometerKm() != null ? vehicle.getCurrentOdometerKm() : 0.0;
            double baseOdometer = schedule.getLastTriggeredOdometerKm() != null ? schedule.getLastTriggeredOdometerKm() : 0.0;
            LocalDate baseDate = schedule.getLastTriggeredDate() != null ? schedule.getLastTriggeredDate() : referenceDate;

            Double dueAtOdometer = schedule.getDistanceIntervalKm() != null
                    ? baseOdometer + schedule.getDistanceIntervalKm()
                    : null;
            LocalDate dueAtDate = schedule.getDateIntervalDays() != null
                    ? baseDate.plusDays(schedule.getDateIntervalDays())
                    : null;

            boolean distanceDue = dueAtOdometer != null && currentOdometer >= dueAtOdometer;
            boolean dateDue = dueAtDate != null && !referenceDate.isBefore(dueAtDate);

            if (distanceDue || dateDue) {
                WorkOrder order = WorkOrder.builder()
                        .vehicleId(vehicle.getId())
                        .scheduleId(schedule.getId())
                        .status(WorkOrderStatus.OPEN)
                        .dueAtOdometer(dueAtOdometer)
                        .dueAtDate(dueAtDate)
                        .partsCost(BigDecimal.ZERO)
                        .laborCost(BigDecimal.ZERO)
                        .build();
                workOrderRepository.save(order);

                schedule.setLastTriggeredOdometerKm(currentOdometer);
                schedule.setLastTriggeredDate(referenceDate);
                scheduleRepository.save(schedule);

                createdCount++;
                log.info("Created preventive WorkOrder for vehicle {} (schedule {}, task '{}')",
                        vehicle.getId(), schedule.getId(), schedule.getTaskType());
            }
        }

        return createdCount;
    }

    private boolean hasCapability(String capabilitiesCsv, String requiredCapability) {
        if (capabilitiesCsv == null || capabilitiesCsv.isBlank()) {
            return false;
        }
        return Arrays.stream(capabilitiesCsv.split(","))
                .map(String::trim)
                .map(String::toUpperCase)
                .anyMatch(requiredCapability::equals);
    }

    private Vehicle findVehicleOrThrow(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable avec l'id : " + vehicleId));
    }

    private MaintenanceScheduleResponse toScheduleResponse(MaintenanceSchedule s) {
        return new MaintenanceScheduleResponse(
                s.getId(),
                s.getVehicleId(),
                s.getTaskType(),
                s.getDistanceIntervalKm(),
                s.getDateIntervalDays(),
                s.getLastTriggeredOdometerKm(),
                s.getLastTriggeredDate(),
                s.isActive(),
                s.getCreatedAt()
        );
    }

    private WorkOrderResponse toWorkOrderResponse(WorkOrder w) {
        return new WorkOrderResponse(
                w.getId(),
                w.getVehicleId(),
                w.getScheduleId(),
                w.getStatus(),
                w.getDueAtOdometer(),
                w.getDueAtDate(),
                w.getPartsCost(),
                w.getLaborCost(),
                w.getCreatedAt()
        );
    }
}
