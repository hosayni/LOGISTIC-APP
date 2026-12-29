package com.smartlogistics.vehicle.controller;

import com.smartlogistics.vehicle.dto.ComplianceStatusResponse;
import com.smartlogistics.vehicle.dto.DocumentDownload;
import com.smartlogistics.vehicle.dto.VehicleDocumentResponse;
import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import com.smartlogistics.vehicle.service.VehicleDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
@Tag(name = "Vehicle Compliance & Documents", description = "Gestion des documents réglementaires et conformité des véhicules")
public class VehicleDocumentController {

    private final VehicleDocumentService vehicleDocumentService;

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Uploader un document réglementaire vers MinIO (bucket vehicle-docs)")
    public ResponseEntity<VehicleDocumentResponse> uploadDocument(
            @PathVariable Long id,
            @RequestParam("docType") VehicleDocumentType docType,
            @RequestParam("referenceNumber") String referenceNumber,
            @RequestParam("issueDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate issueDate,
            @RequestParam("expiryDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
            @RequestPart("file") MultipartFile file
    ) {
        VehicleDocumentResponse response = vehicleDocumentService.uploadDocument(
                id, docType, referenceNumber, issueDate, expiryDate, file
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}/documents")
    @Operation(summary = "Lister les documents réglementaires d'un véhicule")
    public ResponseEntity<List<VehicleDocumentResponse>> getDocuments(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleDocumentService.getVehicleDocuments(id));
    }

    @GetMapping("/{id}/compliance-status")
    @Operation(summary = "Vérifier le statut de conformité réglementaire d'un véhicule")
    public ResponseEntity<ComplianceStatusResponse> getComplianceStatus(@PathVariable Long id) {
        return ResponseEntity.ok(vehicleDocumentService.getComplianceStatus(id));
    }

    @GetMapping("/{id}/documents/{docId}/download")
    @Operation(summary = "Visualiser ou télécharger le fichier d'un document réglementaire")
    public ResponseEntity<byte[]> downloadDocument(
            @PathVariable Long id,
            @PathVariable Long docId
    ) {
        DocumentDownload download = vehicleDocumentService.downloadDocument(id, docId);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(download.contentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentDisposition(
                ContentDisposition.inline().filename(download.fileName()).build()
        );
        return new ResponseEntity<>(download.content(), headers, HttpStatus.OK);
    }
}
