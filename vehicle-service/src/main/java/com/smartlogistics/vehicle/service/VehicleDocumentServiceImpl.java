package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.ComplianceStatusResponse;
import com.smartlogistics.vehicle.dto.DocumentDownload;
import com.smartlogistics.vehicle.dto.VehicleDocumentResponse;
import com.smartlogistics.vehicle.entity.*;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import com.smartlogistics.vehicle.exception.ResourceNotFoundException;
import com.smartlogistics.vehicle.messaging.ComplianceEventPublisher;
import com.smartlogistics.vehicle.repository.ComplianceAlertRepository;
import com.smartlogistics.vehicle.repository.VehicleDocumentRepository;
import com.smartlogistics.vehicle.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class VehicleDocumentServiceImpl implements VehicleDocumentService {

    private static final Set<Integer> REMINDER_OFFSETS = Set.of(30, 15, 7, 1, 0);
    private static final Set<VehicleDocumentType> MANDATORY_DOC_TYPES = Set.of(
            VehicleDocumentType.INSURANCE,
            VehicleDocumentType.REGISTRATION,
            VehicleDocumentType.TECHNICAL_INSPECTION
    );

    private final VehicleRepository vehicleRepository;
    private final VehicleDocumentRepository vehicleDocumentRepository;
    private final ComplianceAlertRepository complianceAlertRepository;
    private final DocumentStorageService documentStorageService;
    private final ComplianceEventPublisher complianceEventPublisher;

    @Override
    @Transactional
    public VehicleDocumentResponse uploadDocument(
            Long vehicleId,
            VehicleDocumentType docType,
            String referenceNumber,
            LocalDate issueDate,
            LocalDate expiryDate,
            MultipartFile file
    ) {
        Vehicle vehicle = findVehicleOrThrow(vehicleId);

        if (referenceNumber == null || referenceNumber.isBlank()) {
            throw new BusinessRuleException("Le numéro de référence du document est obligatoire.");
        }
        if (issueDate == null || expiryDate == null) {
            throw new BusinessRuleException("Les dates d'émission et d'expiration sont obligatoires.");
        }
        if (expiryDate.isBefore(issueDate)) {
            throw new BusinessRuleException("La date d'expiration ne peut pas être antérieure à la date d'émission.");
        }

        String storageKey = documentStorageService.upload(vehicleId, docType, file);

        VehicleDocument document = VehicleDocument.builder()
                .vehicleId(vehicleId)
                .docType(docType)
                .referenceNumber(referenceNumber.trim())
                .issueDate(issueDate)
                .expiryDate(expiryDate)
                .storageKey(storageKey)
                .build();

        VehicleDocument saved = vehicleDocumentRepository.save(document);

        LocalDate today = LocalDate.now();
        if (!saved.getExpiryDate().isAfter(today)) {
            lockVehicleForExpiredDocument(vehicle, saved);
        }

        return toResponse(saved, today);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleDocumentResponse> getVehicleDocuments(Long vehicleId) {
        findVehicleOrThrow(vehicleId);
        LocalDate today = LocalDate.now();
        return vehicleDocumentRepository.findByVehicleIdOrderByExpiryDateAsc(vehicleId)
                .stream()
                .map(doc -> toResponse(doc, today))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ComplianceStatusResponse getComplianceStatus(Long vehicleId) {
        Vehicle vehicle = findVehicleOrThrow(vehicleId);
        LocalDate today = LocalDate.now();
        LocalDate soonThreshold = today.plusDays(30);

        List<VehicleDocument> docs = vehicleDocumentRepository.findByVehicleIdOrderByExpiryDateAsc(vehicleId);

        // Conserver le document le plus récent (date d'expiration la plus lointaine) par type
        java.util.Map<VehicleDocumentType, VehicleDocument> latestByType = new java.util.LinkedHashMap<>();
        for (VehicleDocument doc : docs) {
            latestByType.merge(
                    doc.getDocType(),
                    doc,
                    (existing, candidate) -> candidate.getExpiryDate().isAfter(existing.getExpiryDate()) ? candidate : existing
            );
        }

        List<VehicleDocumentResponse> expiredDocuments = latestByType.values().stream()
                .filter(doc -> !doc.getExpiryDate().isAfter(today))
                .map(doc -> toResponse(doc, today))
                .toList();

        List<VehicleDocumentResponse> expiringSoonDocuments = latestByType.values().stream()
                .filter(doc -> doc.getExpiryDate().isAfter(today) && !doc.getExpiryDate().isAfter(soonThreshold))
                .map(doc -> toResponse(doc, today))
                .toList();

        boolean compliant = expiredDocuments.isEmpty();

        return new ComplianceStatusResponse(
                vehicleId,
                compliant,
                vehicle.getStatus(),
                expiredDocuments,
                expiringSoonDocuments
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentDownload downloadDocument(Long vehicleId, Long documentId) {
        findVehicleOrThrow(vehicleId);
        VehicleDocument document = vehicleDocumentRepository.findById(documentId)
                .filter(doc -> vehicleId.equals(doc.getVehicleId()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Document introuvable avec l'id : " + documentId + " pour le véhicule " + vehicleId
                ));
        return documentStorageService.download(document.getStorageKey());
    }

    @Override
    @Transactional
    public int evaluateDocumentExpirations(LocalDate referenceDate) {
        LocalDate horizon = referenceDate.plusDays(30);
        List<VehicleDocument> candidates = vehicleDocumentRepository.findByExpiryDateLessThanEqual(horizon);
        int alertsCreated = 0;

        for (VehicleDocument doc : candidates) {
            long daysUntilExpiry = ChronoUnit.DAYS.between(referenceDate, doc.getExpiryDate());

            int offset;
            if (daysUntilExpiry <= 0) {
                offset = 0;
            } else if (REMINDER_OFFSETS.contains((int) daysUntilExpiry)) {
                offset = (int) daysUntilExpiry;
            } else {
                continue;
            }

            if (!complianceAlertRepository.existsByDocumentIdAndReminderOffsetDays(doc.getId(), offset)) {
                AlertLevel level = resolveAlertLevel(offset);
                ComplianceAlert alert = ComplianceAlert.builder()
                        .vehicleId(doc.getVehicleId())
                        .documentId(doc.getId())
                        .reminderOffsetDays(offset)
                        .alertLevel(level)
                        .build();
                complianceAlertRepository.save(alert);
                alertsCreated++;
            }

            if (offset == 0 && MANDATORY_DOC_TYPES.contains(doc.getDocType())) {
                vehicleRepository.findById(doc.getVehicleId())
                        .ifPresent(vehicle -> lockVehicleForExpiredDocument(vehicle, doc));
            }
        }

        return alertsCreated;
    }

    private void lockVehicleForExpiredDocument(Vehicle vehicle, VehicleDocument doc) {
        if (vehicle.getStatus() != VehicleStatus.MAINTENANCE) {
            vehicle.setStatus(VehicleStatus.MAINTENANCE);
            vehicleRepository.save(vehicle);
            complianceEventPublisher.publishVehicleComplianceBlocked(
                    vehicle.getId(),
                    doc.getId(),
                    doc.getDocType(),
                    doc.getExpiryDate()
            );
            log.warn("Vehicle {} automatically switched to MAINTENANCE due to expired document {} ({})",
                    vehicle.getId(), doc.getId(), doc.getDocType());
        }
    }

    private AlertLevel resolveAlertLevel(int offsetDays) {
        if (offsetDays <= 0) {
            return AlertLevel.EXPIRED;
        }
        if (offsetDays <= 7) {
            return AlertLevel.CRITICAL;
        }
        return AlertLevel.WARNING;
    }

    private Vehicle findVehicleOrThrow(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable avec l'id : " + vehicleId));
    }

    private VehicleDocumentResponse toResponse(VehicleDocument doc, LocalDate today) {
        return new VehicleDocumentResponse(
                doc.getId(),
                doc.getVehicleId(),
                doc.getDocType(),
                doc.getReferenceNumber(),
                doc.getIssueDate(),
                doc.getExpiryDate(),
                doc.getStorageKey(),
                !doc.getExpiryDate().isAfter(today),
                doc.getCreatedAt()
        );
    }
}
