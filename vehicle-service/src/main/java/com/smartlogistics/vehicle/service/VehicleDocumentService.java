package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.ComplianceStatusResponse;
import com.smartlogistics.vehicle.dto.DocumentDownload;
import com.smartlogistics.vehicle.dto.VehicleDocumentResponse;
import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

public interface VehicleDocumentService {

    VehicleDocumentResponse uploadDocument(
            Long vehicleId,
            VehicleDocumentType docType,
            String referenceNumber,
            LocalDate issueDate,
            LocalDate expiryDate,
            MultipartFile file
    );

    List<VehicleDocumentResponse> getVehicleDocuments(Long vehicleId);

    ComplianceStatusResponse getComplianceStatus(Long vehicleId);

    DocumentDownload downloadDocument(Long vehicleId, Long documentId);

    int evaluateDocumentExpirations(LocalDate referenceDate);
}
