package com.smartlogistics.shipment.controller;

import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.LabelFormat;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.service.LabelGenerationService;
import com.smartlogistics.shipment.service.ShipmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
@Tag(name = "Shipments", description = "Endpoints de gestion des expéditions, colis et notifications")
public class ShipmentController {

    private final ShipmentService shipmentService;
    private final LabelGenerationService labelGenerationService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.smartlogistics.shipment.messaging.OutboxRelayScheduler outboxRelayScheduler;

    @ModelAttribute
    public void guardClientResource(@RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId,
            @PathVariable java.util.Map<String, String> path) {
        if ("CLIENT".equals(role)) {
            if (accountClientId == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            if (path.containsKey("id")) {
                assertShipmentOwner(shipmentService.getShipmentById(Long.valueOf(path.get("id"))).clientId(), role, accountClientId);
            }
            return;
        }
        if ("DRIVER".equals(role)) {
            if (userId == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            if (path.containsKey("id") && !shipmentService.isAssignedToDriver(Long.valueOf(path.get("id")), userId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à une expédition non assignée");
            }
        }
    }

    @PostMapping
    @Operation(summary = "Créer une expédition et ses colis (avec support Idempotency-Key)")
    public ResponseEntity<ShipmentResponse> create(
            @Valid @RequestBody ShipmentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("CLIENT".equals(userRole)) request = request.forClient(accountClientId);
        log.info("Création expédition demandée par {} [{}] (idempotencyKey={})", userEmail, userRole, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shipmentService.createShipment(request, idempotencyKey));
    }

    @PostMapping("/quote")
    @Operation(summary = "Calculer un devis de poids réel, volumétrique et facturable sans persistance")
    public ResponseEntity<ShipmentQuoteResponse> quote(@Valid @RequestBody ShipmentQuoteRequest request) {
        return ResponseEntity.ok(shipmentService.calculateQuote(request));
    }

    @PostMapping(value = "/bulk-import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Importer en masse des expéditions via fichier CSV avec rapport ligne par ligne")
    public ResponseEntity<BulkImportReport> bulkImport(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(shipmentService.bulkImportCsv(file));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une expédition par identifiant")
    public ResponseEntity<ShipmentResponse> getById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        ShipmentResponse response = shipmentService.getShipmentById(id);
        assertShipmentOwner(response.clientId(), userRole, accountClientId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Consulter l'historique immuable des statuts d'une expédition")
    public ResponseEntity<List<StatusHistoryResponse>> getHistory(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("CLIENT".equals(userRole)) {
            assertShipmentOwner(shipmentService.getShipmentById(id).clientId(), userRole, accountClientId);
        }
        return ResponseEntity.ok(shipmentService.getStatusHistory(id));
    }

    @PostMapping("/{id}/labels")
    @Operation(summary = "Générer une étiquette d'expédition (PDF 4x6 ou ZPL 203 dpi) et l'archiver dans MinIO")
    public ResponseEntity<ShippingLabelResponse> generateLabel(
            @PathVariable Long id,
            @RequestParam(defaultValue = "PDF_4X6") LabelFormat format
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(labelGenerationService.generateLabel(id, format));
    }

    @GetMapping("/{id}/labels/download")
    @Operation(summary = "Télécharger l'étiquette d'expédition (PDF ou ZPL)")
    public ResponseEntity<byte[]> downloadLabel(
            @PathVariable Long id,
            @RequestParam(defaultValue = "PDF_4X6") LabelFormat format
    ) {
        LabelGenerationService.DownloadedLabel downloaded = labelGenerationService.downloadLabel(id, format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloaded.filename() + "\"")
                .header("X-Document-Reference", downloaded.pdfReference())
                .contentType(MediaType.parseMediaType(downloaded.contentType()))
                .body(downloaded.content());
    }

    @GetMapping("/tracking/{trackingCode}")
    @Operation(summary = "Consulter une expédition par code de suivi")
    public ResponseEntity<ShipmentResponse> getByTrackingCode(
            @PathVariable String trackingCode,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        ShipmentResponse response = shipmentService.getShipmentByTrackingCode(trackingCode);
        assertShipmentOwner(response.clientId(), userRole, accountClientId);
        if ("DRIVER".equals(userRole) && (userId == null || !shipmentService.isAssignedToDriver(response.id(), userId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à cette expédition");
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(summary = "Lister les expéditions avec pagination et filtres")
    public ResponseEntity<Page<ShipmentResponse>> list(
            @RequestParam(required = false) ShipmentStatus status,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) String trackingCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        Long effectiveClientId = clientId;
        Long effectiveDriverUserId = null;
        if ("CLIENT".equals(userRole)) {
            if (accountClientId == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            effectiveClientId = accountClientId;
        } else if ("DRIVER".equals(userRole)) {
            if (userId == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            effectiveDriverUserId = userId;
        }
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(shipmentService.getShipments(status, effectiveClientId, effectiveDriverUserId, trackingCode, pageable));
    }

    private void assertShipmentOwner(Long ownerClientId, String userRole, Long accountClientId) {
        if ("CLIENT".equals(userRole) && (accountClientId == null || !accountClientId.equals(ownerClientId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à cette expédition");
        }
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Mettre à jour le statut d'une expédition")
    public ResponseEntity<ShipmentResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody StatusUpdateRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if (userEmail != null && (request.status() == ShipmentStatus.DELIVERED || request.status() == ShipmentStatus.RETURNED))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Utilisez la clôture de mission ou la restitution scannée");
        return ResponseEntity.ok(shipmentService.updateStatus(id, request, userEmail));
    }

    @PatchMapping("/{id}/cod")
    @Operation(summary = "Mettre à jour le montant COD (interdit dès le statut PICKED_UP)")
    public ResponseEntity<ShipmentResponse> updateCod(
            @PathVariable Long id,
            @Valid @RequestBody CodUpdateRequest request
    ) {
        return ResponseEntity.ok(shipmentService.updateCodAmount(id, request.codAmount()));
    }

    @PostMapping("/{id}/reprice")
    @Operation(summary = "Recalculer le tarif d'une expédition via billing-service (ADMIN)")
    public ResponseEntity<ShipmentResponse> reprice(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if (userRole != null && !"ADMIN".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        return ResponseEntity.ok(shipmentService.repriceShipment(id));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Annuler une expédition (CLIENT: CREATED uniquement; ADMIN: CREATED ou ASSIGNED)")
    public ResponseEntity<ShipmentResponse> cancel(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Un chauffeur ne peut pas annuler une commande client");
        }
        if ("CLIENT".equals(userRole)) {
            assertShipmentOwner(shipmentService.getShipmentById(id).clientId(), userRole, accountClientId);
            return ResponseEntity.ok(shipmentService.cancelShipment(id, true));
        }
        return ResponseEntity.ok(shipmentService.cancelShipment(id));
    }

    @PostMapping("/{id}/return")
    @Operation(summary = "Créer une demande de retour RMA et générer l'expédition retour associée")
    public ResponseEntity<ReturnRequestResponse> createReturn(
            @PathVariable Long id,
            @Valid @RequestBody RmaCreateRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action non autorisée pour un chauffeur");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shipmentService.createReturnRequest(id, request.reason(), request.parcelIds()));
    }

    @GetMapping("/{id}/returns")
    @Operation(summary = "Lister les demandes de retour RMA associées à une expédition")
    public ResponseEntity<List<ReturnRequestResponse>> getReturns(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action non autorisée pour un chauffeur");
        }
        return ResponseEntity.ok(shipmentService.getReturnRequests(id));
    }

    @PatchMapping("/returns/{returnId}/approve")
    @Operation(summary = "Approuver une demande de retour RMA (REQUESTED -> APPROVED)")
    public ResponseEntity<ReturnRequestResponse> approveReturn(@PathVariable Long returnId) {
        return ResponseEntity.ok(shipmentService.approveReturnRequest(returnId));
    }

    @PatchMapping("/returns/{returnId}/reject")
    @Operation(summary = "Rejeter une demande de retour RMA (REQUESTED -> REJECTED, ADMIN)")
    public ResponseEntity<ReturnRequestResponse> rejectReturn(
            @PathVariable Long returnId,
            @RequestBody(required = false) java.util.Map<String, String> body,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if (userRole != null && !"ADMIN".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        String reason = body != null ? body.getOrDefault("reason", "") : "";
        return ResponseEntity.ok(shipmentService.rejectReturnRequest(returnId, reason));
    }

    @PatchMapping("/returns/{returnId}/complete")
    @Operation(summary = "Clôturer une demande de retour RMA (APPROVED -> COMPLETED)")
    public ResponseEntity<ReturnRequestResponse> completeReturn(@PathVariable Long returnId) {
        return ResponseEntity.ok(shipmentService.completeReturnRequest(returnId));
    }

    @GetMapping("/notifications")
    @Operation(summary = "Consulter l'historique des notifications RabbitMQ")
    public ResponseEntity<List<NotificationLogResponse>> notifications(
            @RequestParam(required = false) Long clientId,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action non autorisée pour un chauffeur");
        }
        if (accountClientId != null) clientId = accountClientId;
        return ResponseEntity.ok(shipmentService.getNotifications(clientId));
    }

    @PostMapping("/{id}/mark-lost")
    @Operation(summary = "Déclarer une expédition perdue (ADMIN, anomalie LOST préalable requise)")
    public ResponseEntity<ShipmentResponse> markLost(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if (userRole != null && !"ADMIN".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        return ResponseEntity.ok(shipmentService.markLost(id));
    }

    @PostMapping("/admin/outbox/replay")
    @Operation(summary = "Rejouer les événements outbox en échec (ADMIN)")
    public ResponseEntity<java.util.Map<String, Integer>> replayOutbox(
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if (userRole != null && !"ADMIN".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        int replayed = outboxRelayScheduler != null ? outboxRelayScheduler.replayFailedEvents() : 0;
        return ResponseEntity.ok(java.util.Map.of("replayed", replayed));
    }
}
