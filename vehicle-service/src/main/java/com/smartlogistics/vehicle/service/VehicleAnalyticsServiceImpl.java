package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.*;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.exception.ResourceNotFoundException;
import com.smartlogistics.vehicle.repository.FuelLogRepository;
import com.smartlogistics.vehicle.repository.InspectionDefectRepository;
import com.smartlogistics.vehicle.repository.InspectionReportRepository;
import com.smartlogistics.vehicle.repository.MaintenanceLogRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class VehicleAnalyticsServiceImpl implements VehicleAnalyticsService {

    private final VehicleRepository vehicleRepository;
    private final InspectionReportRepository inspectionReportRepository;
    private final FuelLogRepository fuelLogRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final InspectionDefectRepository inspectionDefectRepository;

    public VehicleAnalyticsServiceImpl(
            VehicleRepository vehicleRepository,
            InspectionReportRepository inspectionReportRepository,
            FuelLogRepository fuelLogRepository,
            MaintenanceLogRepository maintenanceLogRepository
    ) {
        this(vehicleRepository, inspectionReportRepository, fuelLogRepository, maintenanceLogRepository, null);
    }

    @Autowired
    public VehicleAnalyticsServiceImpl(
            VehicleRepository vehicleRepository,
            InspectionReportRepository inspectionReportRepository,
            FuelLogRepository fuelLogRepository,
            MaintenanceLogRepository maintenanceLogRepository,
            InspectionDefectRepository inspectionDefectRepository
    ) {
        this.vehicleRepository = vehicleRepository;
        this.inspectionReportRepository = inspectionReportRepository;
        this.fuelLogRepository = fuelLogRepository;
        this.maintenanceLogRepository = maintenanceLogRepository;
        this.inspectionDefectRepository = inspectionDefectRepository;
    }

    @Override
    @Transactional
    public InspectionReportResponse submitInspection(Long vehicleId, InspectionReportRequest request) {
        Vehicle vehicle = findVehicleOrThrow(vehicleId);

        List<InspectionDefectRequest> defectRequests = request.defects() != null
                ? request.defects()
                : List.of();

        boolean hasCriticalDefect = defectRequests.stream()
                .anyMatch(d -> d.severity() == DefectSeverity.CRITICAL && !Boolean.TRUE.equals(d.resolved()));

        SafetyStatus effectiveSafetyStatus = hasCriticalDefect
                ? SafetyStatus.UNSAFE
                : (request.safetyStatus() != null ? request.safetyStatus() : SafetyStatus.SAFE);

        InspectionReport report = InspectionReport.builder()
                .vehicleId(vehicleId)
                .driverId(request.driverId())
                .inspectionType(request.inspectionType())
                .safetyStatus(effectiveSafetyStatus)
                .defects(new ArrayList<>())
                .build();

        for (InspectionDefectRequest d : defectRequests) {
            InspectionDefect defect = InspectionDefect.builder()
                    .inspectionReport(report)
                    .category(d.category().trim())
                    .severity(d.severity())
                    .description(d.description().trim())
                    .photoKey(d.photoKey() != null && !d.photoKey().isBlank() ? d.photoKey().trim() : null)
                    .resolved(Boolean.TRUE.equals(d.resolved()))
                    .build();
            report.getDefects().add(defect);
        }

        InspectionReport saved = inspectionReportRepository.save(report);

        if (hasCriticalDefect && vehicle.getStatus() != VehicleStatus.MAINTENANCE) {
            vehicle.setStatus(VehicleStatus.MAINTENANCE);
            vehicleRepository.save(vehicle);
            log.warn("Vehicle {} switched to MAINTENANCE immediately after CRITICAL DVIR defect (report {})",
                    vehicleId, saved.getId());
        }

        return toInspectionResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InspectionReportResponse> getInspections(Long vehicleId) {
        findVehicleOrThrow(vehicleId);
        return inspectionReportRepository.findByVehicleIdOrderBySubmittedAtDesc(vehicleId)
                .stream()
                .map(this::toInspectionResponse)
                .toList();
    }

    @Override
    @Transactional
    public InspectionDefectResponse resolveDefect(Long vehicleId, Long defectId) {
        findVehicleOrThrow(vehicleId);
        InspectionDefect defect = inspectionDefectRepository
                .findByIdAndInspectionReportVehicleId(defectId, vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Défaut d'inspection introuvable avec l'id : " + defectId + " pour le véhicule " + vehicleId
                ));
        defect.setResolved(true);
        InspectionDefect saved = inspectionDefectRepository.save(defect);
        return new InspectionDefectResponse(
                saved.getId(),
                saved.getCategory(),
                saved.getSeverity(),
                saved.getDescription(),
                saved.getPhotoKey(),
                saved.isResolved()
        );
    }

    @Override
    @Transactional
    public FuelLogResponse addFuelLog(Long vehicleId, FuelLogRequest request) {
        Vehicle vehicle = findVehicleOrThrow(vehicleId);
        double currentOdometer = vehicle.getCurrentOdometerKm() != null ? vehicle.getCurrentOdometerKm() : 0.0;
        if (request.odometerKm() > currentOdometer) {
            vehicle.setCurrentOdometerKm(request.odometerKm());
            vehicleRepository.save(vehicle);
        }

        FuelLog fuelLog = FuelLog.builder()
                .vehicleId(vehicleId)
                .odometerKm(request.odometerKm())
                .liters(request.liters().setScale(2, RoundingMode.HALF_UP))
                .totalCost(request.totalCost().setScale(2, RoundingMode.HALF_UP))
                .fullTankFlag(request.fullTankFlag())
                .filledAt(request.filledAt())
                .build();

        FuelLog saved = fuelLogRepository.save(fuelLog);
        return toFuelLogResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FuelLogResponse> getFuelLogs(Long vehicleId) {
        findVehicleOrThrow(vehicleId);
        return fuelLogRepository.findByVehicleIdOrderByFilledAtDescIdDesc(vehicleId)
                .stream()
                .map(this::toFuelLogResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleTcoResponse calculateTco(Long vehicleId, LocalDate from, LocalDate to) {
        findVehicleOrThrow(vehicleId);

        LocalDate effectiveTo = to != null ? to : LocalDate.now();
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusYears(1);
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BusinessRuleException("La date de début 'from' ne peut pas être postérieure à 'to'.");
        }

        List<FuelLog> fuelLogs = fuelLogRepository
                .findByVehicleIdAndFilledAtBetweenOrderByOdometerKmAscFilledAtAsc(vehicleId, effectiveFrom, effectiveTo);
        List<MaintenanceLog> maintenanceLogs = maintenanceLogRepository
                .findByVehicleIdAndDateBetween(vehicleId, effectiveFrom, effectiveTo);

        BigDecimal totalFuelCost = fuelLogs.stream()
                .map(FuelLog::getTotalCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalMaintenanceCost = maintenanceLogs.stream()
                .map(MaintenanceLog::getCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalCost = totalFuelCost.add(totalMaintenanceCost).setScale(2, RoundingMode.HALF_UP);

        double distanceKm = 0.0;
        if (fuelLogs.size() >= 2) {
            double minOdo = fuelLogs.get(0).getOdometerKm();
            double maxOdo = fuelLogs.get(fuelLogs.size() - 1).getOdometerKm();
            if (maxOdo > minOdo) {
                distanceKm = maxOdo - minOdo;
            }
        }

        BigDecimal costPerKm = distanceKm > 0.0
                ? totalCost.divide(BigDecimal.valueOf(distanceKm), 4, RoundingMode.HALF_UP)
                : null;

        BigDecimal litersPer100Km = calculateLitersPer100KmBetweenFullTanks(fuelLogs);

        return new VehicleTcoResponse(
                vehicleId,
                effectiveFrom,
                effectiveTo,
                totalFuelCost,
                totalMaintenanceCost,
                totalCost,
                distanceKm,
                costPerKm,
                litersPer100Km
        );
    }

    private BigDecimal calculateLitersPer100KmBetweenFullTanks(List<FuelLog> sortedFuelLogs) {
        Double lastFullTankOdometer = null;
        BigDecimal accumulatedLitersSinceLastFull = BigDecimal.ZERO;
        BigDecimal totalFullTankLiters = BigDecimal.ZERO;
        double totalFullTankDistance = 0.0;

        for (FuelLog entry : sortedFuelLogs) {
            if (lastFullTankOdometer == null) {
                if (entry.isFullTankFlag()) {
                    lastFullTankOdometer = entry.getOdometerKm();
                    accumulatedLitersSinceLastFull = BigDecimal.ZERO;
                }
                continue;
            }

            accumulatedLitersSinceLastFull = accumulatedLitersSinceLastFull.add(entry.getLiters());

            if (entry.isFullTankFlag()) {
                double segmentDistance = entry.getOdometerKm() - lastFullTankOdometer;
                if (segmentDistance > 0.0) {
                    totalFullTankDistance += segmentDistance;
                    totalFullTankLiters = totalFullTankLiters.add(accumulatedLitersSinceLastFull);
                }
                lastFullTankOdometer = entry.getOdometerKm();
                accumulatedLitersSinceLastFull = BigDecimal.ZERO;
            }
        }

        if (totalFullTankDistance <= 0.0) {
            return null;
        }

        return totalFullTankLiters
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(totalFullTankDistance), 2, RoundingMode.HALF_UP);
    }

    private Vehicle findVehicleOrThrow(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable avec l'id : " + vehicleId));
    }

    private InspectionReportResponse toInspectionResponse(InspectionReport report) {
        List<InspectionDefectResponse> defectResponses = report.getDefects() == null
                ? List.of()
                : report.getDefects().stream()
                .map(d -> new InspectionDefectResponse(
                        d.getId(),
                        d.getCategory(),
                        d.getSeverity(),
                        d.getDescription(),
                        d.getPhotoKey(),
                        d.isResolved()
                ))
                .toList();

        return new InspectionReportResponse(
                report.getId(),
                report.getVehicleId(),
                report.getDriverId(),
                report.getInspectionType(),
                report.getSafetyStatus(),
                report.getSubmittedAt(),
                defectResponses
        );
    }

    private FuelLogResponse toFuelLogResponse(FuelLog fuelLog) {
        return new FuelLogResponse(
                fuelLog.getId(),
                fuelLog.getVehicleId(),
                fuelLog.getOdometerKm(),
                fuelLog.getLiters(),
                fuelLog.getTotalCost(),
                fuelLog.isFullTankFlag(),
                fuelLog.getFilledAt()
        );
    }
}
