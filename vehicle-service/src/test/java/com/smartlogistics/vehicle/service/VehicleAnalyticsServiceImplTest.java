package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.*;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.repository.FuelLogRepository;
import com.smartlogistics.vehicle.repository.InspectionReportRepository;
import com.smartlogistics.vehicle.repository.MaintenanceLogRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleAnalyticsServiceImplTest {

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private InspectionReportRepository inspectionReportRepository;
    @Mock
    private FuelLogRepository fuelLogRepository;
    @Mock
    private MaintenanceLogRepository maintenanceLogRepository;

    private VehicleAnalyticsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VehicleAnalyticsServiceImpl(
                vehicleRepository,
                inspectionReportRepository,
                fuelLogRepository,
                maintenanceLogRepository
        );
    }

    @Test
    void submitInspection_shouldSwitchVehicleToMaintenanceOnCriticalDefect() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").status(VehicleStatus.AVAILABLE).build();
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(inspectionReportRepository.save(any(InspectionReport.class))).thenAnswer(inv -> {
            InspectionReport r = inv.getArgument(0);
            r.setId(50L);
            return r;
        });

        InspectionReportRequest request = new InspectionReportRequest(
                InspectionType.PRE_TRIP,
                7L,
                SafetyStatus.SAFE,
                List.of(new InspectionDefectRequest("BRAKES", DefectSeverity.CRITICAL, "Fuite liquide de frein", null, false))
        );

        InspectionReportResponse response = service.submitInspection(1L, request);

        assertThat(response.safetyStatus()).isEqualTo(SafetyStatus.UNSAFE);
        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.MAINTENANCE);
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    void calculateTco_shouldComputeTotalCostCostPerKmAndLitersPer100KmBetweenFullTanksOnly() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        Vehicle vehicle = Vehicle.builder().id(1L).status(VehicleStatus.AVAILABLE).build();

        FuelLog f1 = FuelLog.builder()
                .id(1L).vehicleId(1L).odometerKm(10000.0).liters(new BigDecimal("60.00"))
                .totalCost(new BigDecimal("720.00")).fullTankFlag(true).filledAt(LocalDate.of(2026, 2, 1)).build();
        FuelLog f2Partial = FuelLog.builder()
                .id(2L).vehicleId(1L).odometerKm(10250.0).liters(new BigDecimal("20.00"))
                .totalCost(new BigDecimal("240.00")).fullTankFlag(false).filledAt(LocalDate.of(2026, 2, 10)).build();
        FuelLog f3Full = FuelLog.builder()
                .id(3L).vehicleId(1L).odometerKm(10500.0).liters(new BigDecimal("30.00"))
                .totalCost(new BigDecimal("360.00")).fullTankFlag(true).filledAt(LocalDate.of(2026, 2, 20)).build();

        MaintenanceLog m1 = MaintenanceLog.builder()
                .id(1L).vehicle(vehicle).date(LocalDate.of(2026, 2, 15))
                .description("Vidange").cost(new BigDecimal("680.00")).build();

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(fuelLogRepository.findByVehicleIdAndFilledAtBetweenOrderByOdometerKmAscFilledAtAsc(1L, from, to))
                .thenReturn(List.of(f1, f2Partial, f3Full));
        when(maintenanceLogRepository.findByVehicleIdAndDateBetween(1L, from, to))
                .thenReturn(List.of(m1));

        VehicleTcoResponse tco = service.calculateTco(1L, from, to);

        assertThat(tco.totalFuelCost()).isEqualByComparingTo("1320.00");
        assertThat(tco.totalMaintenanceCost()).isEqualByComparingTo("680.00");
        assertThat(tco.totalCost()).isEqualByComparingTo("2000.00");
        assertThat(tco.distanceKm()).isEqualTo(500.0);
        assertThat(tco.costPerKm()).isEqualByComparingTo("4.0000");
        // Between f1 (10000, full) and f3 (10500, full): (20 + 30)L over 500km = 10.00 L/100km
        assertThat(tco.litersPer100Km()).isEqualByComparingTo("10.00");
    }

    @Test
    void calculateTco_shouldReturnNullConsumptionWhenFewerThanTwoFullTanks() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        Vehicle vehicle = Vehicle.builder().id(1L).status(VehicleStatus.AVAILABLE).build();

        FuelLog f1 = FuelLog.builder()
                .id(1L).vehicleId(1L).odometerKm(10000.0).liters(new BigDecimal("50.00"))
                .totalCost(new BigDecimal("600.00")).fullTankFlag(true).filledAt(LocalDate.of(2026, 2, 1)).build();
        FuelLog f2 = FuelLog.builder()
                .id(2L).vehicleId(1L).odometerKm(10400.0).liters(new BigDecimal("35.00"))
                .totalCost(new BigDecimal("420.00")).fullTankFlag(false).filledAt(LocalDate.of(2026, 2, 15)).build();

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(fuelLogRepository.findByVehicleIdAndFilledAtBetweenOrderByOdometerKmAscFilledAtAsc(1L, from, to))
                .thenReturn(List.of(f1, f2));
        when(maintenanceLogRepository.findByVehicleIdAndDateBetween(1L, from, to))
                .thenReturn(List.of());

        VehicleTcoResponse tco = service.calculateTco(1L, from, to);

        assertThat(tco.litersPer100Km()).isNull();
        assertThat(tco.costPerKm()).isEqualByComparingTo("2.5500");
    }
}
