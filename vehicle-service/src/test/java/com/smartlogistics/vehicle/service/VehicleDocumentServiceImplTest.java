package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.ComplianceStatusResponse;
import com.smartlogistics.vehicle.dto.DocumentDownload;
import com.smartlogistics.vehicle.dto.VehicleDocumentResponse;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.messaging.ComplianceEventPublisher;
import com.smartlogistics.vehicle.repository.ComplianceAlertRepository;
import com.smartlogistics.vehicle.repository.VehicleDocumentRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleDocumentServiceImplTest {

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleDocumentRepository vehicleDocumentRepository;
    @Mock
    private ComplianceAlertRepository complianceAlertRepository;
    @Mock
    private DocumentStorageService documentStorageService;
    @Mock
    private ComplianceEventPublisher complianceEventPublisher;

    private VehicleDocumentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VehicleDocumentServiceImpl(
                vehicleRepository,
                vehicleDocumentRepository,
                complianceAlertRepository,
                documentStorageService,
                complianceEventPublisher
        );
    }

    @Test
    void uploadDocument_shouldStoreInMinioAndPersistDocument() {
        Vehicle vehicle = Vehicle.builder()
                .id(1L).licensePlate("111-A-1").type(VehicleType.TRUCK)
                .maxWeightKg(10000.0).maxVolumeM3(30.0).status(VehicleStatus.AVAILABLE).build();
        MockMultipartFile file = new MockMultipartFile("file", "assurance.pdf", "application/pdf", "pdf-bytes".getBytes());
        LocalDate issueDate = LocalDate.now().minusMonths(1);
        LocalDate expiryDate = LocalDate.now().plusMonths(11);

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(documentStorageService.upload(1L, VehicleDocumentType.INSURANCE, file))
                .thenReturn("vehicles/1/insurance/uuid-assurance.pdf");
        when(vehicleDocumentRepository.save(any(VehicleDocument.class))).thenAnswer(inv -> {
            VehicleDocument d = inv.getArgument(0);
            d.setId(10L);
            return d;
        });

        VehicleDocumentResponse response = service.uploadDocument(
                1L, VehicleDocumentType.INSURANCE, "INS-2026-001", issueDate, expiryDate, file
        );

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.storageKey()).isEqualTo("vehicles/1/insurance/uuid-assurance.pdf");
        assertThat(response.expired()).isFalse();
        verify(complianceEventPublisher, never()).publishVehicleComplianceBlocked(any(), any(), any(), any());
    }

    @Test
    void uploadDocument_shouldRejectExpiryBeforeIssueDate() {
        Vehicle vehicle = Vehicle.builder().id(1L).status(VehicleStatus.AVAILABLE).build();
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", "data".getBytes());
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));

        assertThatThrownBy(() -> service.uploadDocument(
                1L,
                VehicleDocumentType.REGISTRATION,
                "REG-1",
                LocalDate.of(2026, 5, 10),
                LocalDate.of(2026, 5, 1),
                file
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getComplianceStatus_shouldReturnNonCompliantWhenExpiredDocumentExists() {
        Vehicle vehicle = Vehicle.builder().id(1L).status(VehicleStatus.MAINTENANCE).build();
        VehicleDocument expired = VehicleDocument.builder()
                .id(10L).vehicleId(1L).docType(VehicleDocumentType.INSURANCE)
                .referenceNumber("INS-OLD").issueDate(LocalDate.now().minusYears(1))
                .expiryDate(LocalDate.now().minusDays(2)).storageKey("k1").build();
        VehicleDocument validSoon = VehicleDocument.builder()
                .id(11L).vehicleId(1L).docType(VehicleDocumentType.TECHNICAL_INSPECTION)
                .referenceNumber("VT-2026").issueDate(LocalDate.now().minusMonths(11))
                .expiryDate(LocalDate.now().plusDays(15)).storageKey("k2").build();

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleDocumentRepository.findByVehicleIdOrderByExpiryDateAsc(1L))
                .thenReturn(List.of(expired, validSoon));

        ComplianceStatusResponse status = service.getComplianceStatus(1L);

        assertThat(status.compliant()).isFalse();
        assertThat(status.expiredDocuments()).hasSize(1);
        assertThat(status.expiringSoonDocuments()).hasSize(1);
    }

    @Test
    void evaluateDocumentExpirations_shouldCreateAlertsLockVehicleAndPublishEventOnExpiry() {
        LocalDate refDate = LocalDate.of(2026, 12, 26);

        VehicleDocument doc30 = VehicleDocument.builder()
                .id(101L).vehicleId(1L).docType(VehicleDocumentType.REGISTRATION)
                .expiryDate(refDate.plusDays(30)).build();
        VehicleDocument doc7 = VehicleDocument.builder()
                .id(102L).vehicleId(1L).docType(VehicleDocumentType.TECHNICAL_INSPECTION)
                .expiryDate(refDate.plusDays(7)).build();
        VehicleDocument docExpired = VehicleDocument.builder()
                .id(103L).vehicleId(2L).docType(VehicleDocumentType.INSURANCE)
                .expiryDate(refDate).build();

        Vehicle vehicle2 = Vehicle.builder()
                .id(2L).licensePlate("222-B-2").type(VehicleType.VAN)
                .maxWeightKg(3500.0).maxVolumeM3(12.0).status(VehicleStatus.AVAILABLE).build();

        when(vehicleDocumentRepository.findByExpiryDateLessThanEqual(refDate.plusDays(30)))
                .thenReturn(List.of(doc30, doc7, docExpired));
        when(complianceAlertRepository.existsByDocumentIdAndReminderOffsetDays(any(), any())).thenReturn(false);
        when(vehicleRepository.findById(2L)).thenReturn(Optional.of(vehicle2));

        int created = service.evaluateDocumentExpirations(refDate);

        assertThat(created).isEqualTo(3);

        ArgumentCaptor<ComplianceAlert> alertCaptor = ArgumentCaptor.forClass(ComplianceAlert.class);
        verify(complianceAlertRepository, times(3)).save(alertCaptor.capture());
        List<ComplianceAlert> alerts = alertCaptor.getAllValues();
        assertThat(alerts).extracting(ComplianceAlert::getAlertLevel)
                .containsExactly(AlertLevel.WARNING, AlertLevel.CRITICAL, AlertLevel.EXPIRED);

        assertThat(vehicle2.getStatus()).isEqualTo(VehicleStatus.MAINTENANCE);
        verify(vehicleRepository).save(vehicle2);
        verify(complianceEventPublisher).publishVehicleComplianceBlocked(
                2L, 103L, VehicleDocumentType.INSURANCE, refDate
        );
    }

    @Test
    void evaluateDocumentExpirations_shouldSkipDuplicateAlerts() {
        LocalDate refDate = LocalDate.of(2026, 12, 26);
        VehicleDocument doc15 = VehicleDocument.builder()
                .id(201L).vehicleId(1L).docType(VehicleDocumentType.INSURANCE)
                .expiryDate(refDate.plusDays(15)).build();

        when(vehicleDocumentRepository.findByExpiryDateLessThanEqual(refDate.plusDays(30)))
                .thenReturn(List.of(doc15));
        when(complianceAlertRepository.existsByDocumentIdAndReminderOffsetDays(201L, 15)).thenReturn(true);

        int created = service.evaluateDocumentExpirations(refDate);

        assertThat(created).isZero();
        verify(complianceAlertRepository, never()).save(any());
    }

    @Test
    void downloadDocument_shouldReturnFileBytesAndContentTypeFromStorage() {
        Vehicle vehicle = Vehicle.builder().id(1L).status(VehicleStatus.AVAILABLE).build();
        VehicleDocument doc = VehicleDocument.builder()
                .id(10L).vehicleId(1L).docType(VehicleDocumentType.INSURANCE)
                .storageKey("vehicles/1/insurance/uuid-assurance.pdf").build();
        DocumentDownload expected = new DocumentDownload("pdf-content".getBytes(), "application/pdf", "assurance.pdf");

        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleDocumentRepository.findById(10L)).thenReturn(Optional.of(doc));
        when(documentStorageService.download("vehicles/1/insurance/uuid-assurance.pdf")).thenReturn(expected);

        DocumentDownload result = service.downloadDocument(1L, 10L);

        assertThat(result.fileName()).isEqualTo("assurance.pdf");
        assertThat(result.contentType()).isEqualTo("application/pdf");
        assertThat(result.content()).isEqualTo("pdf-content".getBytes());
    }
}
