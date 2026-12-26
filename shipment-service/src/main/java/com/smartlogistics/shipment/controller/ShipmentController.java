package com.smartlogistics.shipment.controller;

import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.service.ShipmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
@Tag(name = "Shipments", description = "Endpoints de gestion des expéditions, colis et notifications")
public class ShipmentController {

    private final ShipmentService shipmentService;

    @PostMapping
    @Operation(summary = "Créer une expédition et ses colis (avec support Idempotency-Key)")
    public ResponseEntity<ShipmentResponse> create(
            @Valid @RequestBody ShipmentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        log.info("Création expédition demandée par {} [{}] (idempotencyKey={})", userEmail, userRole, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shipmentService.createShipment(request, idempotencyKey));
    }

    @PostMapping("/quote")
    @Operation(summary = "Calculer un devis de poids réel, volumétrique et facturable sans persistance")
    public ResponseEntity<ShipmentQuoteResponse> quote(@Valid @RequestBody ShipmentQuoteRequest request) {
        return ResponseEntity.ok(shipmentService.calculateQuote(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une expédition par identifiant")
    public ResponseEntity<ShipmentResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(shipmentService.getShipmentById(id));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Consulter l'historique immuable des statuts d'une expédition")
    public ResponseEntity<List<StatusHistoryResponse>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(shipmentService.getStatusHistory(id));
    }

    @GetMapping("/tracking/{trackingCode}")
    @Operation(summary = "Consulter une expédition par code de suivi")
    public ResponseEntity<ShipmentResponse> getByTrackingCode(@PathVariable String trackingCode) {
        return ResponseEntity.ok(shipmentService.getShipmentByTrackingCode(trackingCode));
    }

    @GetMapping
    @Operation(summary = "Lister les expéditions avec pagination et filtres")
    public ResponseEntity<Page<ShipmentResponse>> list(
            @RequestParam(required = false) ShipmentStatus status,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) String trackingCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(shipmentService.getShipments(status, clientId, trackingCode, pageable));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Mettre à jour le statut d'une expédition")
    public ResponseEntity<ShipmentResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody StatusUpdateRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        return ResponseEntity.ok(shipmentService.updateStatus(id, request, userEmail));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Annuler une expédition (uniquement si CREATED ou ASSIGNED)")
    public ResponseEntity<ShipmentResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(shipmentService.cancelShipment(id));
    }

    @GetMapping("/notifications")
    @Operation(summary = "Consulter l'historique des notifications RabbitMQ")
    public ResponseEntity<List<NotificationLogResponse>> notifications(
            @RequestParam(required = false) Long clientId
    ) {
        return ResponseEntity.ok(shipmentService.getNotifications(clientId));
    }
}
