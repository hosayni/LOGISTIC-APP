package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.MaintenanceScheduleRequest;
import com.smartlogistics.vehicle.dto.MaintenanceScheduleResponse;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.mapper.VehicleMapper;
import com.smartlogistics.vehicle.repository.MaintenanceScheduleRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import com.smartlogistics.vehicle.repository.WorkOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PreventiveMaintenanceServiceImplTest {

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private MaintenanceScheduleRepository scheduleRepository;
    @Mock
    private WorkOrderRepository workOrderRepository;

    private PreventiveMaintenanceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PreventiveMaintenanceServiceImpl(
                vehicleRepository,
                scheduleRepository,
                workOrderRepository,
                new VehicleMapper()
        );
    }

    @Test
    void updateOdometer_shouldRejectRegression() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(10000.0).maxVolumeM3(30.0).currentOdometerKm(52000.0)
                .status(VehicleStatus.AVAILABLE).build();
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));

        assertThatThrownBy(() -> service.updateOdometer(1L, 51000.0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Régression");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void updateOdometer_shouldAdvanceOdometer() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(10000.0).maxVolumeM3(30.0).currentOdometerKm(52000.0)
                .status(VehicleStatus.AVAILABLE).build();
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse updated = service.updateOdometer(1L, 55000.0);

        assertThat(updated.currentOdometerKm()).isEqualTo(55000.0);
    }

    @Test
    void createSchedule_shouldPersistActiveSchedule() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).currentOdometerKm(10000.0).status(VehicleStatus.AVAILABLE).build();
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(scheduleRepository.save(any(MaintenanceSchedule.class))).thenAnswer(inv -> {
            MaintenanceSchedule s = inv.getArgument(0);
            s.setId(5L);
            return s;
        });

        MaintenanceScheduleResponse response = service.createSchedule(
                new MaintenanceScheduleRequest(1L, "OIL_CHANGE", 15000.0, 180, true)
        );

        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.active()).isTrue();
        assertThat(response.distanceIntervalKm()).isEqualTo(15000.0);
    }

    @Test
    void evaluatePreventiveMaintenance_shouldGenerateWorkOrderWhenOdometerDue() {
        LocalDate refDate = LocalDate.of(2026, 12, 26);
        Vehicle vehicle = Vehicle.builder()
                .id(1L).currentOdometerKm(30500.0).status(VehicleStatus.AVAILABLE).build();
        MaintenanceSchedule schedule = MaintenanceSchedule.builder()
                .id(10L).vehicleId(1L).taskType("BRAKE_CHECK")
                .distanceIntervalKm(10000.0).lastTriggeredOdometerKm(20000.0)
                .lastTriggeredDate(refDate.minusMonths(2)).active(true).build();

        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(schedule));
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(workOrderRepository.existsByScheduleIdAndStatusIn(eq(10L), any())).thenReturn(false);

        int generated = service.evaluatePreventiveMaintenance(refDate);

        assertThat(generated).isEqualTo(1);
        verify(workOrderRepository).save(any(WorkOrder.class));
        verify(scheduleRepository).save(schedule);
    }

    @Test
    void getEligibleVehicles_shouldFilterByPayloadLicenseClassAndCapability() {
        Vehicle matching = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(12000.0).maxVolumeM3(35.0).maxPayloadKg(8000.0)
                .requiredLicenseClass(LicenseClass.C).capabilities("COLD_CHAIN,TAIL_LIFT")
                .status(VehicleStatus.AVAILABLE).build();
        Vehicle wrongLicense = Vehicle.builder()
                .id(2L).licensePlate("222-B-2").type(VehicleType.VAN)
                .maxWeightKg(3500.0).maxVolumeM3(12.0).maxPayloadKg(1500.0)
                .requiredLicenseClass(LicenseClass.B).capabilities("COLD_CHAIN")
                .status(VehicleStatus.AVAILABLE).build();

        when(vehicleRepository.findByStatus(VehicleStatus.AVAILABLE))
                .thenReturn(List.of(matching, wrongLicense));

        List<VehicleResponse> eligible = service.getEligibleVehicles(5000.0, LicenseClass.C, "cold_chain");

        assertThat(eligible).hasSize(1);
        assertThat(eligible.get(0).licensePlate()).isEqualTo("111-A-1");
    }
}
