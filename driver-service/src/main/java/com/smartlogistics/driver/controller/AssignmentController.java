package com.smartlogistics.driver.controller;

import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.entity.ProofType;
import com.smartlogistics.driver.entity.DriverIncident;
import com.smartlogistics.driver.entity.AssignmentStatus;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.repository.DriverIncidentRepository;
import jakarta.validation.constraints.NotNull;
import com.smartlogistics.driver.service.AssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/assignments")
@RequiredArgsConstructor
@Tag(name = "Assignments", description = "Affectations résilientes, Saga rollback, ePOD photo, échecs/RTS et réaffectations")
public class AssignmentController {

    private final AssignmentService assignmentService;
    private final com.smartlogistics.driver.repository.DriverRepository drivers;
    private final com.smartlogistics.driver.repository.AssignmentRepository missions;

    private final DriverIncidentRepository incidents;

    public record Report(@NotNull DriverIncident.Type type) {}

    @PostMapping("/{id}/incidents")
    @ResponseStatus(HttpStatus.CREATED)
    public DriverIncident report(@PathVariable Long id, @Valid @RequestBody Report report,
                                 @RequestHeader("X-User-Role") String role) {
        if (!"DRIVER".equals(role))
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
        var mission = missions.findById(id)
                .filter(m -> m.getStatus() == AssignmentStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Mission inactive"));
        return incidents.save(new DriverIncident(mission, report.type()));
    }

    @GetMapping("/incidents")
    public List<DriverIncident> recentIncidents() {
        return incidents.findTop50ByOrderByReportedAtDesc();
    }

    @ModelAttribute
    public void verifyOwnership(@RequestHeader("X-User-Role") String role,
                                @RequestHeader("X-User-Id") Long userId,
                                @PathVariable java.util.Map<String,String> path) {
        if ("ADMIN".equals(role)) return;
        var denied = new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
        if (!"DRIVER".equals(role)) throw denied;
        Long driver = drivers.findByUserId(userId).orElseThrow(() -> denied).getId();
        if (path.containsKey("driverId") && driver.toString().equals(path.get("driverId"))) return;
        if (path.containsKey("id") && missions.findById(Long.valueOf(path.get("id")))
                .filter(m -> driver.equals(m.getDriverId())).isPresent()) return;
        throw denied;
    }

    @PostMapping
    @Operation(summary = "Déprécié (410 Gone) : utilisez POST /api/route-plans/dispatch")
    public ResponseEntity<java.util.Map<String, String>> create(
            @Valid @RequestBody AssignmentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(java.util.Map.of(
                        "error", "Gone",
                        "message", "Endpoint déprécié : utilisez POST /api/route-plans/dispatch"
                ));
    }

    @GetMapping
    @Operation(summary = "Lister toutes les affectations")
    public ResponseEntity<List<AssignmentResponse>> findAll() {
        return ResponseEntity.ok(assignmentService.getAllAssignments());
    }

    @GetMapping("/driver/{driverId}")
    @Operation(summary = "Lister les affectations d'un chauffeur")
    public ResponseEntity<List<AssignmentResponse>> findByDriver(@PathVariable Long driverId) {
        return ResponseEntity.ok(assignmentService.getAssignmentsByDriver(driverId));
    }

    @PatchMapping("/{id}/complete")
    @Operation(summary = "Clôturer une affectation et libérer automatiquement le chauffeur et le véhicule")
    public ResponseEntity<AssignmentResponse> complete(
            @PathVariable Long id, @RequestParam(required = false) java.math.BigDecimal received
    ) {
        return ResponseEntity.ok(assignmentService.completeAssignment(id, true, received));
    }

    @PostMapping("/reconcile")
    @Operation(summary = "Synchroniser les missions actives avec les statuts finaux des expéditions (ADMIN)")
    public ResponseEntity<AssignmentService.ReconcileResult> reconcile() {
        return ResponseEntity.ok(assignmentService.reconcileStaleAssignments());
    }

    @PostMapping(value = "/{id}/pod/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Uploader la photo/signature du colis (ePOD MinIO/local, JPG/PNG/WEBP, max 5 Mo)")
    public ResponseEntity<DeliveryProofResponse> uploadPod(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "proofType", defaultValue = "PHOTO") ProofType proofType,
            @RequestParam(value = "recipientName", required = false) String recipientName,
            @RequestParam(value = "capturedLat", required = false) Double capturedLat,
            @RequestParam(value = "capturedLng", required = false) Double capturedLng
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assignmentService.uploadDeliveryProof(id, file, proofType, recipientName, capturedLat, capturedLng));
    }

    @PostMapping("/{id}/pod/send-otp")
    @Operation(summary = "Générer un code OTP 6 chiffres (hash BCrypt) et l'envoyer via Mailpit")
    public ResponseEntity<OtpStatusResponse> sendOtp(
            @PathVariable Long id,
            @Valid @RequestBody SendOtpRequest request
    ) {
        return ResponseEntity.ok(assignmentService.sendDeliveryOtp(id, request));
    }

    @PostMapping("/{id}/pod/verify-otp")
    @Operation(summary = "Vérifier le code OTP 6 chiffres et enregistrer la preuve OTP_PIN")
    public ResponseEntity<OtpStatusResponse> verifyOtp(
            @PathVariable Long id,
            @Valid @RequestBody VerifyOtpRequest request
    ) {
        return ResponseEntity.ok(assignmentService.verifyDeliveryOtp(id, request));
    }

    @GetMapping("/{id}/pod")
    @Operation(summary = "Lister les preuves de livraison (photos ePOD) d'une affectation")
    public ResponseEntity<List<DeliveryProofResponse>> getProofs(@PathVariable Long id) {
        return ResponseEntity.ok(assignmentService.getDeliveryProofs(id));
    }

    @GetMapping("/{id}/pod/{proofId}/file")
    @Operation(summary = "Afficher / télécharger l'image preuve de livraison")
    public ResponseEntity<Resource> getProofFile(
            @PathVariable Long id,
            @PathVariable Long proofId
    ) {
        AssignmentService.ProofFilePayload payload = assignmentService.loadProofFile(id, proofId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(payload.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + payload.filename() + "\"")
                .body(payload.resource());
    }

    @PostMapping("/{id}/fail")
    @Operation(summary = "Signaler un échec de livraison (replanification auto ou RETURN_TO_SENDER après 3 essais / REFUSED)")
    public ResponseEntity<DeliveryAttemptResponse> fail(
            @PathVariable Long id,
            @Valid @RequestBody FailDeliveryRequest request
    ) {
        return ResponseEntity.ok(assignmentService.failAssignment(id, request));
    }

    @GetMapping("/{id}/attempts")
    @Operation(summary = "Consulter l'historique des tentatives de livraison d'une affectation")
    public ResponseEntity<List<DeliveryAttemptResponse>> getAttempts(@PathVariable Long id) {
        return ResponseEntity.ok(assignmentService.getDeliveryAttempts(id));
    }

    @PostMapping("/{id}/reassign")
    @Operation(summary = "Réaffecter en urgence une mission active vers un autre chauffeur/véhicule")
    public ResponseEntity<AssignmentResponse> reassign(
            @PathVariable Long id,
            @Valid @RequestBody ReassignRequest request
    ) {
        return ResponseEntity.ok(assignmentService.reassignAssignment(id, request));
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Annuler une affectation active et libérer automatiquement le chauffeur et le véhicule")
    public ResponseEntity<AssignmentResponse> cancel(
            @PathVariable Long id,
            @RequestParam(required = false) String reason
    ) {
        return ResponseEntity.ok(assignmentService.cancelAssignment(id, reason));
    }
}
