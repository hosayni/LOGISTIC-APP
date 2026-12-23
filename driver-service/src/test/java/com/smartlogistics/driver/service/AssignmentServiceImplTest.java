package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.ShipmentIntegrationService;
import com.smartlogistics.driver.client.VehicleIntegrationService;
import com.smartlogistics.driver.dto.AssignmentRequest;
import com.smartlogistics.driver.dto.AssignmentResponse;
import com.smartlogistics.driver.dto.ShipmentDto;
import com.smartlogistics.driver.dto.VehicleDto;
import com.smartlogistics.driver.entity.Assignment;
import com.smartlogistics.driver.entity.AssignmentStatus;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.RemoteServiceUnavailableException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceImplTest {

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private VehicleIntegrationService vehicleIntegrationService;

    @Mock
    private ShipmentIntegrationService shipmentIntegrationService;

    private AssignmentServiceImpl assignmentService;

    @BeforeEach
    void setUp() {
        assignmentService = new AssignmentServiceImpl(
                assignmentRepository,
                driverRepository,
                vehicleIntegrationService,
                shipmentIntegrationService,
                new DriverMapper()
        );
    }

    @Test
    void createAssignment_shouldSucceedAndSynchronizeStatuses() {
        Driver driver = Driver.builder()
                .id(1L).fullName("Youssef Amrani").email("youssef@smartlogistics.com")
                .phone("0600000000").licenseNumber("MA-100").licenseCategory("C")
                .status(DriverStatus.AVAILABLE)
                .build();
        VehicleDto availableVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "AVAILABLE");
        VehicleDto inUseVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "IN_USE");
        ShipmentDto assignedShipment = new ShipmentDto(100L, "SL-2026-001", "ASSIGNED", 1200.0, 4.5);

        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L)).thenReturn(availableVehicle);
        when(vehicleIntegrationService.updateVehicleStatus(10L, "IN_USE")).thenReturn(inUseVehicle);
        when(shipmentIntegrationService.assignShipment(100L)).thenReturn(assignedShipment);
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> {
            Assignment saved = inv.getArgument(0);
            saved.setId(50L);
            return saved;
        });

        AssignmentResponse response = assignmentService.createAssignment(
                new AssignmentRequest(1L, 10L, 100L, "Livraison Casablanca")
        );

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.status()).isEqualTo(AssignmentStatus.ACTIVE);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.ON_DELIVERY);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "IN_USE");
        verify(shipmentIntegrationService).assignShipment(100L);
    }

    @Test
    void createAssignment_shouldFailWhenDriverIsNotAvailable() {
        Driver busyDriver = Driver.builder()
                .id(1L).fullName("Busy Driver").status(DriverStatus.ON_DELIVERY).build();
        when(driverRepository.findById(1L)).thenReturn(Optional.of(busyDriver));

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("n'est pas disponible");
        verifyNoInteractions(vehicleIntegrationService, shipmentIntegrationService);
    }

    @Test
    void createAssignment_shouldFailWhenVehicleIsInMaintenance() {
        Driver driver = Driver.builder().id(1L).fullName("Free Driver").status(DriverStatus.AVAILABLE).build();
        VehicleDto maintenanceVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Renault", "Master", "VAN", 3500.0, 12.0, "MAINTENANCE");

        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L)).thenReturn(maintenanceVehicle);

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("MAINTENANCE");
        verify(vehicleIntegrationService, never()).updateVehicleStatus(any(), any());
        verifyNoInteractions(shipmentIntegrationService);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void createAssignment_shouldPropagateFallbackErrorWhenVehicleServiceIsDown() {
        Driver driver = Driver.builder().id(1L).fullName("Free Driver").status(DriverStatus.AVAILABLE).build();

        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L))
                .thenThrow(new RemoteServiceUnavailableException(
                        "Le service véhicules (vehicle-service) est temporairement indisponible."
                ));

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("vehicle-service")
                .hasMessageContaining("indisponible");

        verify(assignmentRepository, never()).save(any());
        verify(driverRepository, never()).save(any());
        verifyNoInteractions(shipmentIntegrationService);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void completeAssignment_shouldReleaseDriverAndVehicle() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now())
                .build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();
        VehicleDto freedVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "AVAILABLE");

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(vehicleIntegrationService.updateVehicleStatus(10L, "AVAILABLE")).thenReturn(freedVehicle);
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentResponse completed = assignmentService.completeAssignment(50L);

        assertThat(completed.status()).isEqualTo(AssignmentStatus.COMPLETED);
        assertThat(completed.completedAt()).isNotNull();
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
    }

    @Test
    void completeAssignment_shouldFailWhenAlreadyCompleted() {
        Assignment alreadyCompleted = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.COMPLETED).assignedAt(Instant.now()).completedAt(Instant.now())
                .build();
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(alreadyCompleted));

        assertThatThrownBy(() -> assignmentService.completeAssignment(50L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("COMPLETED");
        verifyNoInteractions(vehicleIntegrationService);
    }
}
