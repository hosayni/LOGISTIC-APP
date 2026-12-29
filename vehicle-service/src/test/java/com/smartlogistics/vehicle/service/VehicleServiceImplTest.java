package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.MaintenanceLogRequest;
import com.smartlogistics.vehicle.dto.MaintenanceLogResponse;
import com.smartlogistics.vehicle.dto.VehicleRequest;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.entity.MaintenanceLog;
import com.smartlogistics.vehicle.entity.Vehicle;
import com.smartlogistics.vehicle.entity.VehicleStatus;
import com.smartlogistics.vehicle.entity.VehicleType;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.exception.DuplicateResourceException;
import com.smartlogistics.vehicle.exception.ResourceNotFoundException;
import com.smartlogistics.vehicle.mapper.VehicleMapper;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleServiceImplTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private MaintenanceLogRepository maintenanceLogRepository;

    private VehicleServiceImpl vehicleService;

    @BeforeEach
    void setUp() {
        vehicleService = new VehicleServiceImpl(vehicleRepository, maintenanceLogRepository, new VehicleMapper());
    }

    @Test
    void createVehicle_shouldPersistAndUppercasePlate() {
        VehicleRequest request = new VehicleRequest("12345-a-6", VehicleType.TRUCK, 12000.0, 35.0, null);
        when(vehicleRepository.existsByLicensePlateIgnoreCase("12345-A-6")).thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> {
            Vehicle v = inv.getArgument(0);
            v.setId(1L);
            return v;
        });

        VehicleResponse response = vehicleService.createVehicle(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.licensePlate()).isEqualTo("12345-A-6");
        assertThat(response.status()).isEqualTo(VehicleStatus.AVAILABLE);
    }

    @Test
    void createVehicle_shouldThrowConflictWhenPlateExists() {
        VehicleRequest request = new VehicleRequest("12345-A-6", VehicleType.VAN, 3500.0, 12.0, VehicleStatus.AVAILABLE);
        when(vehicleRepository.existsByLicensePlateIgnoreCase("12345-A-6")).thenReturn(true);

        assertThatThrownBy(() -> vehicleService.createVehicle(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("12345-A-6");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void getAvailableVehicles_shouldNeverReturnMaintenanceVehiclesAndFilterByCapacity() {
        Vehicle availableLarge = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(10000.0).maxVolumeM3(30.0).status(VehicleStatus.AVAILABLE).build();
        Vehicle maintenanceLarge = Vehicle.builder()
                .id(2L).licensePlate("222-B-2").type(VehicleType.TRUCK)
                .maxWeightKg(15000.0).maxVolumeM3(40.0).status(VehicleStatus.MAINTENANCE).build();
        Vehicle availableTooSmall = Vehicle.builder()
                .id(3L).licensePlate("333-C-3").type(VehicleType.MOTORCYCLE)
                .maxWeightKg(50.0).maxVolumeM3(0.5).status(VehicleStatus.AVAILABLE).build();

        when(vehicleRepository.findAvailableByCapacity(VehicleStatus.AVAILABLE, 2000.0, 10.0))
                .thenReturn(List.of(availableLarge, maintenanceLarge, availableTooSmall));

        List<VehicleResponse> result = vehicleService.getAvailableVehicles(2000.0, 10.0);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).licensePlate()).isEqualTo("111-A-1");
        assertThat(result.get(0).status()).isEqualTo(VehicleStatus.AVAILABLE);
    }

    @Test
    void updateVehicleStatus_shouldRejectAssigningMaintenanceVehicleToInUse() {
        Vehicle maintenance = Vehicle.builder()
                .id(2L).licensePlate("222-B-2").type(VehicleType.VAN)
                .maxWeightKg(3000.0).maxVolumeM3(12.0).status(VehicleStatus.MAINTENANCE).build();
        when(vehicleRepository.lockForStatusChange(2L)).thenReturn(Optional.of(maintenance));

        assertThatThrownBy(() -> vehicleService.updateVehicleStatus(2L, VehicleStatus.IN_USE))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("MAINTENANCE");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void addMaintenanceLog_shouldPersistLogAndSwitchVehicleToMaintenance() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(10000.0).maxVolumeM3(30.0).status(VehicleStatus.AVAILABLE).build();
        MaintenanceLogRequest request = new MaintenanceLogRequest(
                LocalDate.of(2026, 12, 22),
                "Vidange complète et révision freins",
                new BigDecimal("2500.00")
        );

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(maintenanceLogRepository.save(any(MaintenanceLog.class))).thenAnswer(inv -> {
            MaintenanceLog saved = inv.getArgument(0);
            saved.setId(9L);
            return saved;
        });
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        MaintenanceLogResponse response = vehicleService.addMaintenanceLog(1L, request);

        assertThat(response.id()).isEqualTo(9L);
        assertThat(response.vehicleId()).isEqualTo(1L);
        assertThat(response.cost()).isEqualByComparingTo("2500.00");
        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.MAINTENANCE);
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    void getVehicleById_shouldThrowNotFoundWhenMissing() {
        when(vehicleRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> vehicleService.getVehicleById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
