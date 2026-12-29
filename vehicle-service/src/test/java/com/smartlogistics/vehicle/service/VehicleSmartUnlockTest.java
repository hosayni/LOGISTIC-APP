package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.InspectionDefectResponse;
import com.smartlogistics.vehicle.dto.VehicleResponse;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.mapper.VehicleMapper;
import com.smartlogistics.vehicle.repository.*;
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
class VehicleSmartUnlockTest {

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private MaintenanceLogRepository maintenanceLogRepository;
    @Mock
    private VehicleDocumentRepository vehicleDocumentRepository;
    @Mock
    private InspectionDefectRepository inspectionDefectRepository;
    @Mock
    private InspectionReportRepository inspectionReportRepository;
    @Mock
    private FuelLogRepository fuelLogRepository;

    private VehicleServiceImpl vehicleService;
    private VehicleAnalyticsServiceImpl analyticsService;

    @BeforeEach
    void setUp() {
        vehicleService = new VehicleServiceImpl(
                vehicleRepository,
                maintenanceLogRepository,
                new VehicleMapper(),
                vehicleDocumentRepository,
                inspectionDefectRepository
        );
        analyticsService = new VehicleAnalyticsServiceImpl(
                vehicleRepository,
                inspectionReportRepository,
                fuelLogRepository,
                maintenanceLogRepository,
                inspectionDefectRepository
        );
    }

    @Test
    void updateVehicleStatus_shouldBlockReleaseWhenExpiredDocumentNotRenewed() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(5000.0).maxVolumeM3(20.0).status(VehicleStatus.MAINTENANCE).build();
        VehicleDocument expiredInsurance = VehicleDocument.builder()
                .id(10L).vehicleId(1L).docType(VehicleDocumentType.INSURANCE)
                .expiryDate(LocalDate.now().minusDays(5)).build();

        when(vehicleRepository.lockForStatusChange(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleDocumentRepository.findByVehicleIdOrderByExpiryDateAsc(1L))
                .thenReturn(List.of(expiredInsurance));

        assertThatThrownBy(() -> vehicleService.updateVehicleStatus(1L, VehicleStatus.AVAILABLE))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("INSURANCE");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void updateVehicleStatus_shouldAllowReleaseWhenExpiredDocumentWasRenewed() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(5000.0).maxVolumeM3(20.0).status(VehicleStatus.MAINTENANCE).build();
        VehicleDocument oldExpired = VehicleDocument.builder()
                .id(10L).vehicleId(1L).docType(VehicleDocumentType.INSURANCE)
                .expiryDate(LocalDate.now().minusDays(5)).build();
        VehicleDocument renewed = VehicleDocument.builder()
                .id(11L).vehicleId(1L).docType(VehicleDocumentType.INSURANCE)
                .expiryDate(LocalDate.now().plusYears(1)).build();

        when(vehicleRepository.lockForStatusChange(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleDocumentRepository.findByVehicleIdOrderByExpiryDateAsc(1L))
                .thenReturn(List.of(oldExpired, renewed));
        when(inspectionDefectRepository.existsByInspectionReportVehicleIdAndSeverityAndResolvedFalse(1L, DefectSeverity.CRITICAL))
                .thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse response = vehicleService.updateVehicleStatus(1L, VehicleStatus.AVAILABLE);

        assertThat(response.status()).isEqualTo(VehicleStatus.AVAILABLE);
    }

    @Test
    void updateVehicleStatus_shouldBlockReleaseWhenUnresolvedCriticalDefectExists() {
        Vehicle vehicle = Vehicle.builder()
                .id(2L).licensePlate("222-B-2").type(VehicleType.VAN)
                .maxWeightKg(3500.0).maxVolumeM3(12.0).status(VehicleStatus.MAINTENANCE).build();

        when(vehicleRepository.lockForStatusChange(2L)).thenReturn(Optional.of(vehicle));
        when(vehicleDocumentRepository.findByVehicleIdOrderByExpiryDateAsc(2L)).thenReturn(List.of());
        when(inspectionDefectRepository.existsByInspectionReportVehicleIdAndSeverityAndResolvedFalse(2L, DefectSeverity.CRITICAL))
                .thenReturn(true);

        assertThatThrownBy(() -> vehicleService.updateVehicleStatus(2L, VehicleStatus.AVAILABLE))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("CRITIQUE");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void resolveDefect_shouldMarkDefectResolved() {
        Vehicle vehicle = Vehicle.builder().id(2L).status(VehicleStatus.MAINTENANCE).build();
        InspectionDefect defect = InspectionDefect.builder()
                .id(99L).category("BRAKES").severity(DefectSeverity.CRITICAL)
                .description("Freins usés").resolved(false).build();

        when(vehicleRepository.findById(2L)).thenReturn(Optional.of(vehicle));
        when(inspectionDefectRepository.findByIdAndInspectionReportVehicleId(99L, 2L))
                .thenReturn(Optional.of(defect));
        when(inspectionDefectRepository.save(any(InspectionDefect.class))).thenAnswer(inv -> inv.getArgument(0));

        InspectionDefectResponse res = analyticsService.resolveDefect(2L, 99L);

        assertThat(res.resolved()).isTrue();
        assertThat(res.id()).isEqualTo(99L);
    }

    @Test
    void deleteVehicle_shouldDeleteWhenNotInUse() {
        Vehicle vehicle = Vehicle.builder()
                .id(3L).licensePlate("333-C-3").status(VehicleStatus.AVAILABLE).build();
        when(vehicleRepository.findById(3L)).thenReturn(Optional.of(vehicle));

        vehicleService.deleteVehicle(3L);

        verify(vehicleRepository).delete(vehicle);
    }

    @Test
    void deleteVehicle_shouldRejectWhenVehicleIsInUse() {
        Vehicle vehicle = Vehicle.builder()
                .id(4L).licensePlate("444-D-4").status(VehicleStatus.IN_USE).build();
        when(vehicleRepository.findById(4L)).thenReturn(Optional.of(vehicle));

        assertThatThrownBy(() -> vehicleService.deleteVehicle(4L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("IN_USE");
        verify(vehicleRepository, never()).delete(any());
    }
}
