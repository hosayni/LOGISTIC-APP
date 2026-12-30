package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.ShipmentIntegrationService;
import com.smartlogistics.driver.client.VehicleIntegrationService;
import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.RemoteServiceUnavailableException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DeliveryAttemptRepository;
import com.smartlogistics.driver.repository.DeliveryProofRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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
    private DeliveryAttemptRepository deliveryAttemptRepository;

    @Mock
    private DeliveryProofRepository deliveryProofRepository;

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
                deliveryAttemptRepository,
                deliveryProofRepository,
                vehicleIntegrationService,
                shipmentIntegrationService,
                new DriverMapper()
        );
    }

    @Test
    void createAssignment_shouldSucceedAndSynchronizeStatuses() {
        Driver driver = Driver.builder()
                .id(1L).fullName("Youssef Amrani").email("youssef@smartlogistics.com")
                .phone("0600000000").licenseNumber("MA-100").licenseCategory("C").licenseClasses("B,C")
                .status(DriverStatus.AVAILABLE)
                .build();
        VehicleDto availableVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "AVAILABLE");
        VehicleDto inUseVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "IN_USE");
        ShipmentDto shipment = new ShipmentDto(100L, "SL-2026-001", "CREATED", 1200.0, 4.5);
        ShipmentDto assignedShipment = new ShipmentDto(100L, "SL-2026-001", "ASSIGNED", 1200.0, 4.5);

        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L)).thenReturn(availableVehicle);
        when(shipmentIntegrationService.getShipmentById(100L)).thenReturn(shipment);
        when(vehicleIntegrationService.updateVehicleStatus(10L, "IN_USE")).thenReturn(inUseVehicle);
        when(shipmentIntegrationService.assignShipment(100L)).thenReturn(assignedShipment);
        when(deliveryAttemptRepository.countByShipmentId(100L)).thenReturn(0);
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
    void createAssignment_shouldReturnExistingAssignmentForDuplicateIdempotencyKey() {
        Assignment existing = Assignment.builder()
                .id(77L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .idempotencyKey("idem-abc-123").status(AssignmentStatus.ACTIVE)
                .assignedAt(Instant.now()).build();
        when(assignmentRepository.findByIdempotencyKey("idem-abc-123")).thenReturn(Optional.of(existing));

        AssignmentResponse response = assignmentService.createAssignment(
                new AssignmentRequest(1L, 10L, 100L, null), "idem-abc-123"
        );

        assertThat(response.id()).isEqualTo(77L);
        assertThat(response.idempotencyKey()).isEqualTo("idem-abc-123");
        verifyNoInteractions(driverRepository, vehicleIntegrationService, shipmentIntegrationService);
    }

    @Test
    void createAssignment_shouldRollbackVehicleWhenShipmentServiceFails() {
        Driver driver = Driver.builder()
                .id(1L).fullName("Free Driver").licenseCategory("C").licenseClasses("C")
                .status(DriverStatus.AVAILABLE).build();
        VehicleDto availableVehicle = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "AVAILABLE");

        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L)).thenReturn(availableVehicle);
        when(vehicleIntegrationService.updateVehicleStatus(10L, "IN_USE")).thenReturn(availableVehicle);
        when(shipmentIntegrationService.assignShipment(100L))
                .thenThrow(new RemoteServiceUnavailableException("shipment-service temporairement indisponible"));

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(RemoteServiceUnavailableException.class)
                .hasMessageContaining("shipment-service");

        // Vérifie la compensation SAGA : le véhicule est remis à AVAILABLE !
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "IN_USE");
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
        verify(assignmentRepository, never()).save(any());
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void createAssignment_shouldRejectWhenLicenseCategoryIncompatibleWithTruck() {
        Driver bDriver = Driver.builder()
                .id(1L).fullName("B Driver").licenseCategory("B").licenseClasses("B")
                .status(DriverStatus.AVAILABLE).build();
        VehicleDto truck = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "AVAILABLE");

        when(driverRepository.findById(1L)).thenReturn(Optional.of(bDriver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L)).thenReturn(truck);

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("TRUCK");
        verify(vehicleIntegrationService, never()).updateVehicleStatus(any(), any());
    }

    @Test
    void createAssignment_shouldRejectWhenDriverLicenseIsExpired() {
        Driver expired = Driver.builder()
                .id(1L).fullName("Expired Driver").licenseCategory("C")
                .licenseExpiryDate(LocalDate.now().minusDays(2))
                .status(DriverStatus.AVAILABLE).build();
        when(driverRepository.findById(1L)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("expiré");
        verifyNoInteractions(vehicleIntegrationService, shipmentIntegrationService);
    }

    @Test
    void createAssignment_shouldRejectWhenHosDrivingMinutesExhausted() {
        Driver tired = Driver.builder()
                .id(1L).fullName("Tired Driver").licenseCategory("C")
                .maxDailyDrivingMinutes(540).usedDrivingMinutesToday(540)
                .status(DriverStatus.AVAILABLE).build();
        when(driverRepository.findById(1L)).thenReturn(Optional.of(tired));

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("HOS");
        verifyNoInteractions(vehicleIntegrationService, shipmentIntegrationService);
    }

    @Test
    void createAssignment_shouldRejectWhenShipmentExceedsVehicleCapacity() {
        Driver driver = Driver.builder()
                .id(1L).fullName("Free Driver").licenseCategory("C").licenseClasses("C")
                .status(DriverStatus.AVAILABLE).build();
        VehicleDto smallVan = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Renault", "Kangoo", "VAN", 500.0, 3.0, "AVAILABLE");
        ShipmentDto heavyShipment = new ShipmentDto(100L, "SL-2026-HEAVY", "CREATED", 1200.0, 2.0);

        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByVehicleIdAndStatus(10L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByShipmentIdAndStatus(100L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(vehicleIntegrationService.getVehicleById(10L)).thenReturn(smallVan);
        when(shipmentIntegrationService.getShipmentById(100L)).thenReturn(heavyShipment);

        assertThatThrownBy(() -> assignmentService.createAssignment(new AssignmentRequest(1L, 10L, 100L, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Capacité poids insuffisante");
        verify(vehicleIntegrationService, never()).updateVehicleStatus(any(), any());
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
        Driver driver = Driver.builder().id(1L).fullName("Free Driver").licenseCategory("B").status(DriverStatus.AVAILABLE).build();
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
        Driver driver = Driver.builder().id(1L).fullName("Free Driver").licenseCategory("C").status(DriverStatus.AVAILABLE).build();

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
    void codRequiresExactReceiptEvenWithProof() {
        Assignment active = Assignment.builder().id(50L).shipmentId(100L).driverId(1L).status(AssignmentStatus.ACTIVE).build();
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryProofRepository.existsByAssignmentIdAndProofTypeNot(50L, ProofType.FAILURE_EVIDENCE)).thenReturn(true);
        when(shipmentIntegrationService.getShipmentById(100L)).thenReturn(
                new ShipmentDto(100L, "SL-100", "OUT_FOR_DELIVERY", 1d, 1d, "COD", new java.math.BigDecimal("1500")));
        assertThatThrownBy(() -> assignmentService.completeAssignment(50L, true)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> assignmentService.completeAssignment(50L, true, java.math.BigDecimal.TEN))
                .isInstanceOf(BusinessRuleException.class);
        verify(shipmentIntegrationService, never()).updateShipmentStatus(100L, "DELIVERED");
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

        when(shipmentIntegrationService.getShipmentById(100L)).thenReturn(new ShipmentDto(100L, "SL-100", "OUT_FOR_DELIVERY", 1d, 1d));
        when(shipmentIntegrationService.updateShipmentStatus(100L, "DELIVERED")).thenReturn(new ShipmentDto(100L, "SL-100", "DELIVERED", 1d, 1d));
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

    @Test
    void badAddressDoesNotScheduleASecondTrip() {
        Assignment active = Assignment.builder().id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryAttemptRepository.save(any(DeliveryAttempt.class))).thenAnswer(inv -> inv.getArgument(0));
        when(shipmentIntegrationService.recordFailure(100L, "INVALID_ADDRESS", null))
                .thenReturn(new com.smartlogistics.driver.dto.ShipmentDto(100L, "T", "FAILED", 1d, 1d));
        var result = assignmentService.failAssignment(50L,
                new FailDeliveryRequest(FailureReason.INVALID_ADDRESS, null, LocalDate.now().plusDays(1)));
        assertThat(result.nextAction()).isEqualTo(NextAction.ADDRESS_REVIEW);
        assertThat(result.rescheduledDate()).isNull();
    }

    @Test
    void failAssignment_shouldScheduleReattemptOnFirstAbsenceAndReleaseResources() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryAttemptRepository.countByShipmentId(100L)).thenReturn(0);
        when(deliveryAttemptRepository.save(any(DeliveryAttempt.class))).thenAnswer(inv -> {
            DeliveryAttempt a = inv.getArgument(0);
            a.setId(5L);
            return a;
        });
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        when(shipmentIntegrationService.recordFailure(100L, "CUSTOMER_ABSENT", LocalDate.now().plusDays(1)))
                .thenReturn(new com.smartlogistics.driver.dto.ShipmentDto(100L, "T", "FAILED", 1d, 1d));
        DeliveryAttemptResponse result = assignmentService.failAssignment(
                50L, new FailDeliveryRequest(FailureReason.CUSTOMER_ABSENT, "Client injoignable", null)
        );

        assertThat(result.attemptNumber()).isEqualTo(1);
        assertThat(result.nextAction()).isEqualTo(NextAction.REATTEMPT_NEXT_DAY);
        assertThat(result.rescheduledDate()).isEqualTo(LocalDate.now().plusDays(1));
        assertThat(active.getStatus()).isEqualTo(AssignmentStatus.FAILED);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
    }

    @Test
    void failAssignment_shouldReturnToSenderOnRefusedOrThirdAttempt() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryAttemptRepository.countByShipmentId(100L)).thenReturn(2); // 3ème tentative
        when(deliveryAttemptRepository.save(any(DeliveryAttempt.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        when(shipmentIntegrationService.updateShipmentStatus(100L, "RETURN_IN_PROGRESS"))
                .thenReturn(new com.smartlogistics.driver.dto.ShipmentDto(100L, "T", "RETURN_IN_PROGRESS", 1d, 1d));
        DeliveryAttemptResponse result = assignmentService.failAssignment(
                50L, new FailDeliveryRequest(FailureReason.REFUSED, "Colis refusé par le destinataire", null)
        );

        verify(shipmentIntegrationService).updateShipmentStatus(100L, "RETURN_IN_PROGRESS");
        assertThat(result.attemptNumber()).isEqualTo(3);
        assertThat(result.nextAction()).isEqualTo(NextAction.RETURN_TO_SENDER);
        assertThat(active.getStatus()).isEqualTo(AssignmentStatus.RETURN_TO_SENDER);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
    }

    @Test
    void reassignAssignment_shouldSwapDriverAndVehicleAndFreeOldResources() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver oldDriver = Driver.builder().id(1L).fullName("Old Driver").status(DriverStatus.ON_DELIVERY).build();
        Driver newDriver = Driver.builder().id(2L).fullName("New Driver").licenseCategory("C").licenseClasses("C").status(DriverStatus.AVAILABLE).build();
        VehicleDto newVehicle = new VehicleDto(20L, "99999-B-1", "99999-B-1", "Volvo", "FM", "TRUCK", 15000.0, 40.0, "AVAILABLE");

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(driverRepository.findById(2L)).thenReturn(Optional.of(newDriver));
        when(driverRepository.findById(1L)).thenReturn(Optional.of(oldDriver));
        when(vehicleIntegrationService.getVehicleById(20L)).thenReturn(newVehicle);
        when(vehicleIntegrationService.updateVehicleStatus(20L, "IN_USE")).thenReturn(newVehicle);
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentResponse reassigned = assignmentService.reassignAssignment(
                50L, new ReassignRequest(2L, 20L, "Panne moteur véhicule #10")
        );

        assertThat(reassigned.driverId()).isEqualTo(2L);
        assertThat(reassigned.vehicleId()).isEqualTo(20L);
        assertThat(oldDriver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(newDriver.getStatus()).isEqualTo(DriverStatus.ON_DELIVERY);
        verify(vehicleIntegrationService).updateVehicleStatus(20L, "IN_USE");
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
    }

    @Test
    void uploadDeliveryProof_shouldStoreValidImageAndPersistMetadata() throws Exception {
        Path tempDir = Files.createTempDirectory("epod-test-");
        ReflectionTestUtils.setField(assignmentService, "podUploadDir", tempDir.toString());

        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        MockMultipartFile photo = new MockMultipartFile(
                "file", "colis.jpg", "image/jpeg", new byte[]{1, 2, 3, 4, 5}
        );

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryProofRepository.save(any(DeliveryProof.class))).thenAnswer(inv -> {
            DeliveryProof p = inv.getArgument(0);
            p.setId(9L);
            return p;
        });

        DeliveryProofResponse saved = assignmentService.uploadDeliveryProof(50L, photo, ProofType.PHOTO, "Ahmed Tazi");

        assertThat(saved.id()).isEqualTo(9L);
        assertThat(saved.proofType()).isEqualTo(ProofType.PHOTO);
        assertThat(saved.recipientName()).isEqualTo("Ahmed Tazi");
        assertThat(saved.downloadUrl()).isEqualTo("/api/assignments/50/pod/9/file");
        verify(deliveryProofRepository).save(any(DeliveryProof.class));
    }

    @Test
    void uploadDeliveryProof_shouldRejectNonImageFile() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        MockMultipartFile pdf = new MockMultipartFile(
                "file", "doc.pdf", "application/pdf", new byte[]{1, 2, 3}
        );
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));

        assertThatThrownBy(() -> assignmentService.uploadDeliveryProof(50L, pdf, ProofType.PHOTO, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Format de fichier non autorisé");
        verify(deliveryProofRepository, never()).save(any());
    }

    @Test
    void completeAssignment_shouldRejectWhenPodRequiredAndNoPhotoExists() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryProofRepository.existsByAssignmentIdAndProofTypeNot(50L, ProofType.FAILURE_EVIDENCE)).thenReturn(false);

        assertThatThrownBy(() -> assignmentService.completeAssignment(50L, true))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Preuve de remise obligatoire");
        verifyNoInteractions(vehicleIntegrationService);
    }

    @Test
    void completeAssignment_shouldSucceedWhenPodRequiredAndPhotoExists() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();
        VehicleDto freed = new VehicleDto(10L, "12345-A-1", "12345-A-1", "Volvo", "FH16", "TRUCK", 15000.0, 40.0, "AVAILABLE");

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(deliveryProofRepository.existsByAssignmentIdAndProofTypeNot(50L, ProofType.FAILURE_EVIDENCE)).thenReturn(true);
        when(vehicleIntegrationService.updateVehicleStatus(10L, "AVAILABLE")).thenReturn(freed);
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        when(shipmentIntegrationService.getShipmentById(100L)).thenReturn(new ShipmentDto(100L, "SL-100", "OUT_FOR_DELIVERY", 1d, 1d));
        when(shipmentIntegrationService.updateShipmentStatus(100L, "DELIVERED")).thenReturn(new ShipmentDto(100L, "SL-100", "DELIVERED", 1d, 1d));
        AssignmentResponse completed = assignmentService.completeAssignment(50L, true);

        assertThat(completed.status()).isEqualTo(AssignmentStatus.COMPLETED);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void transferDoesNotReleaseResourcesUntilLastMission() {
        var em = mock(jakarta.persistence.EntityManager.class);
        ReflectionTestUtils.setField(assignmentService, "em", em);
        var plan = RoutePlan.builder().id(7L).destinationHub("RAB").status(RoutePlanStatus.DISPATCHED).build();
        var mission = Assignment.builder().id(1L).routePlanId(7L).driverId(2L).vehicleId(3L).shipmentId(4L).build();
        when(em.find(RoutePlan.class,7L)).thenReturn(plan);
        when(em.find(RoutePlan.class,7L,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)).thenReturn(plan);
        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(mission));
        when(assignmentRepository.save(mission)).thenReturn(mission);
        when(assignmentRepository.countByRoutePlanIdAndStatus(7L,AssignmentStatus.ACTIVE)).thenReturn(2L);
        when(shipmentIntegrationService.getShipmentById(4L)).thenReturn(new ShipmentDto(4L,"ABC","AT_HUB",1d,1d));
        assignmentService.completeAssignment(1L,true);
        assertThat(plan.getStatus()).isEqualTo(RoutePlanStatus.DISPATCHED);
        verifyNoInteractions(vehicleIntegrationService, driverRepository, deliveryProofRepository);
        verify(shipmentIntegrationService, never()).updateShipmentStatus(4L,"DELIVERED");
    }

    @Test
    void cancelAssignment_shouldCancelReleaseResourcesAndNotifyShipmentService() {
        Assignment active = Assignment.builder()
                .id(50L).driverId(1L).vehicleId(10L).shipmentId(100L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();

        when(assignmentRepository.findById(50L)).thenReturn(Optional.of(active));
        when(shipmentIntegrationService.releaseAssignment(100L)).thenReturn("CREATED");
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentResponse cancelled = assignmentService.cancelAssignment(50L, "Annulation client");

        assertThat(cancelled.status()).isEqualTo(AssignmentStatus.CANCELLED);
        assertThat(cancelled.completedAt()).isNotNull();
        assertThat(cancelled.notes()).contains("Annulation client");
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
        verify(shipmentIntegrationService).releaseAssignment(100L);
        verify(shipmentIntegrationService, never()).updateShipmentStatus(anyLong(), anyString());
    }

    @Test
    void onlinePaidCodCompletesWithoutCashCollectionOrDriverBillingConfirm() {
        var billingClient = mock(com.smartlogistics.driver.client.BillingClient.class);
        ReflectionTestUtils.setField(assignmentService, "billing", billingClient);

        Assignment active = Assignment.builder()
                .id(60L).driverId(1L).vehicleId(10L).shipmentId(200L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();
        ShipmentDto onlinePaidCod = new ShipmentDto(
                200L, "SL-200", "OUT_FOR_DELIVERY", 2d, 1d, "COD", new java.math.BigDecimal("450.00"), "PAID");

        when(assignmentRepository.findById(60L)).thenReturn(Optional.of(active));
        when(deliveryProofRepository.existsByAssignmentIdAndProofTypeNot(60L, ProofType.FAILURE_EVIDENCE)).thenReturn(true);
        when(shipmentIntegrationService.getShipmentById(200L)).thenReturn(onlinePaidCod);
        when(shipmentIntegrationService.updateShipmentStatus(200L, "DELIVERED")).thenReturn(onlinePaidCod);
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentResponse res = assignmentService.completeAssignment(60L, true, null);
        assertThat(res.status()).isEqualTo(AssignmentStatus.COMPLETED);
        verifyNoInteractions(billingClient);
    }

    @Test
    void completeAssignment_shouldStillCompleteAndFreeDriverWhenVehicleReleaseFails() {
        Assignment active = Assignment.builder()
                .id(61L).driverId(1L).vehicleId(10L).shipmentId(201L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();
        ShipmentDto delivered = new ShipmentDto(201L, "SL-201", "DELIVERED", 1d, 1d);

        when(assignmentRepository.findById(61L)).thenReturn(Optional.of(active));
        when(shipmentIntegrationService.getShipmentById(201L)).thenReturn(delivered);
        when(vehicleIntegrationService.updateVehicleStatus(10L, "AVAILABLE"))
                .thenThrow(new RemoteServiceUnavailableException("vehicle-service down"));
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentResponse res = assignmentService.completeAssignment(61L);

        assertThat(res.status()).isEqualTo(AssignmentStatus.COMPLETED);
        assertThat(driver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
    }

    @Test
    void reconcileStaleAssignments_shouldCloseDeliveredAndCancelledMissionsAndFreeOrphanDrivers() {
        Assignment staleDelivered = Assignment.builder()
                .id(70L).driverId(1L).vehicleId(10L).shipmentId(14L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Assignment staleCancelled = Assignment.builder()
                .id(71L).driverId(2L).vehicleId(11L).shipmentId(15L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        Driver driver1 = Driver.builder().id(1L).fullName("Driver 1").status(DriverStatus.ON_DELIVERY).build();
        Driver orphanDriver = Driver.builder().id(3L).fullName("Orphan Driver").status(DriverStatus.ON_DELIVERY).build();

        when(assignmentRepository.findByStatus(AssignmentStatus.ACTIVE))
                .thenReturn(List.of(staleDelivered, staleCancelled));
        when(shipmentIntegrationService.getShipmentById(14L))
                .thenReturn(new ShipmentDto(14L, "SL-14", "DELIVERED", 1d, 1d));
        when(shipmentIntegrationService.getShipmentById(15L))
                .thenReturn(new ShipmentDto(15L, "SL-15", "CANCELLED", 1d, 1d));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assignmentRepository.existsByDriverIdAndStatus(1L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(assignmentRepository.existsByDriverIdAndStatus(2L, AssignmentStatus.ACTIVE)).thenReturn(true);
        when(assignmentRepository.existsByDriverIdAndStatus(3L, AssignmentStatus.ACTIVE)).thenReturn(false);
        when(driverRepository.findById(1L)).thenReturn(Optional.of(driver1));
        when(driverRepository.findByStatus(DriverStatus.ON_DELIVERY)).thenReturn(List.of(orphanDriver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentService.ReconcileResult result = assignmentService.reconcileStaleAssignments();

        assertThat(result.completedAssignments()).isEqualTo(1);
        assertThat(result.cancelledAssignments()).isEqualTo(1);
        assertThat(result.releasedDrivers()).isEqualTo(2);
        assertThat(staleDelivered.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);
        assertThat(staleDelivered.getNotes()).contains("DELIVERED");
        assertThat(staleCancelled.getStatus()).isEqualTo(AssignmentStatus.CANCELLED);
        assertThat(staleCancelled.getNotes()).contains("CANCELLED");
        assertThat(driver1.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(orphanDriver.getStatus()).isEqualTo(DriverStatus.AVAILABLE);
        verify(vehicleIntegrationService).updateVehicleStatus(10L, "AVAILABLE");
        verify(vehicleIntegrationService).updateVehicleStatus(11L, "AVAILABLE");
    }

    @Test
    void codWithPaidShippingFeeStillRequiresExactCashCollection() {
        Assignment active = Assignment.builder()
                .id(72L).driverId(1L).vehicleId(10L).shipmentId(202L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        ShipmentDto codWithPaidFee = new ShipmentDto(
                202L, "SL-202", "OUT_FOR_DELIVERY", 2d, 1d, "COD",
                new java.math.BigDecimal("400.00"), "PAID", "PAID", "UNPAID");

        when(assignmentRepository.findById(72L)).thenReturn(Optional.of(active));
        when(deliveryProofRepository.existsByAssignmentIdAndProofTypeNot(72L, ProofType.FAILURE_EVIDENCE)).thenReturn(true);
        when(shipmentIntegrationService.getShipmentById(202L)).thenReturn(codWithPaidFee);

        assertThatThrownBy(() -> assignmentService.completeAssignment(72L, true, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("montant exact");
        verify(shipmentIntegrationService, never()).updateShipmentStatus(202L, "DELIVERED");
    }

    @Test
    void cancelAssignment_shouldPropagateInTransitErrorWithoutReleasingResources() {
        Assignment active = Assignment.builder()
                .id(73L).driverId(1L).vehicleId(10L).shipmentId(203L)
                .status(AssignmentStatus.ACTIVE).assignedAt(Instant.now()).build();
        when(assignmentRepository.findById(73L)).thenReturn(Optional.of(active));
        when(shipmentIntegrationService.releaseAssignment(203L))
                .thenThrow(new BusinessRuleException("Signalez un incident ou un transfert"));

        assertThatThrownBy(() -> assignmentService.cancelAssignment(73L, "test"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Signalez un incident");
        assertThat(active.getStatus()).isEqualTo(AssignmentStatus.ACTIVE);
        verifyNoInteractions(vehicleIntegrationService);
        verify(driverRepository, never()).save(any());
        verify(shipmentIntegrationService, never()).updateShipmentStatus(anyLong(), anyString());
    }
}
