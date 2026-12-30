package com.smartlogistics.driver.service;

import com.smartlogistics.driver.client.ShipmentIntegrationService;
import com.smartlogistics.driver.client.VehicleIntegrationService;
import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.mapper.DriverMapper;
import com.smartlogistics.driver.repository.AssignmentRepository;
import com.smartlogistics.driver.repository.DeliveryAttemptRepository;
import com.smartlogistics.driver.repository.DeliveryProofRepository;
import com.smartlogistics.driver.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssignmentServiceImpl implements AssignmentService {

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;

    private RoutePlan readyPlan(Assignment assignment) {
        var plan = em.find(RoutePlan.class, assignment.getRoutePlanId());
        if (Boolean.TRUE.equals(plan.getManifestPending()) || plan.getRescuePreviousUser() != null)
            throw new BusinessRuleException("Synchronisation de la tournée en cours");
        return plan;
    }

    private boolean lastMission(Assignment mission) {
        if (mission.getRoutePlanId() == null) return true;
        RoutePlan plan = em.find(RoutePlan.class, mission.getRoutePlanId(), jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (plan == null) return true;
        if (assignmentRepository.countByRoutePlanIdAndStatus(plan.getId(), AssignmentStatus.ACTIVE) > 1) return false;
        plan.setStatus(RoutePlanStatus.COMPLETED);
        return true;
    }

    private static final long MAX_POD_FILE_SIZE_BYTES = 5L * 1024L * 1024L; // 5 Mo
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp"
    );

    private final AssignmentRepository assignmentRepository;
    private final DriverRepository driverRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final DeliveryProofRepository deliveryProofRepository;
    private final VehicleIntegrationService vehicleIntegrationService;
    private final ShipmentIntegrationService shipmentIntegrationService;
    private final DriverMapper driverMapper;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired(required = false)
    private PodStorageService podStorageService;

    @Autowired
    private com.smartlogistics.driver.client.BillingClient billing;

    @Autowired(required = false)
    private OtpMailService otpMailService;

    @Autowired(required = false)
    private DriverShiftService driverShiftService;

    @Value("${pod.upload-dir:./uploads/epod}")
    private String podUploadDir = "./uploads/epod";

    @Override
    @Transactional
    public AssignmentResponse createAssignment(AssignmentRequest request) {
        return createAssignment(request, null);
    }

    @Override
    @Transactional
    public AssignmentResponse createAssignment(AssignmentRequest request, String idempotencyKey) {
        // 1. Idempotence : rejouer la réponse existante si la même clé a déjà été traitée
        String cleanKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        if (cleanKey != null) {
            Optional<Assignment> existing = assignmentRepository.findByIdempotencyKey(cleanKey);
            if (existing.isPresent()) {
                log.info("Idempotence détectée pour Idempotency-Key={} -> affectation #{}",
                        cleanKey, existing.get().getId());
                return driverMapper.toResponse(existing.get());
            }
        }

        // 2. Vérifications chauffeur (disponibilité, permis non expiré, HOS)
        Driver driver = driverRepository.findById(request.driverId())
                .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + request.driverId()));

        validateDriverEligibility(driver, null);

        if (assignmentRepository.existsByDriverIdAndStatus(request.driverId(), AssignmentStatus.ACTIVE)) {
            throw new BusinessRuleException("Le chauffeur #" + request.driverId() + " a déjà une affectation active");
        }
        if (assignmentRepository.existsByVehicleIdAndStatus(request.vehicleId(), AssignmentStatus.ACTIVE)) {
            throw new BusinessRuleException("Le véhicule #" + request.vehicleId() + " est déjà engagé dans une affectation active");
        }
        if (assignmentRepository.existsByShipmentIdAndStatus(request.shipmentId(), AssignmentStatus.ACTIVE)) {
            throw new BusinessRuleException("L'expédition #" + request.shipmentId() + " est déjà affectée");
        }

        VehicleDto vehicle = eligibleVehicle(driver, request.vehicleId());
        // 5. Vérification capacité poids/volume (si les métriques d'expédition sont renseignées)
        ShipmentDto shipment = null;
        try {
            shipment = shipmentIntegrationService.getShipmentById(request.shipmentId());
        } catch (RuntimeException ex) {
            // Si getShipmentById n'est pas stubbé ou renvoie une erreur lors de la vérification préalable,
            // l'appel assignShipment() ci-dessous appliquera Resilience4j + compensation Saga.
            log.debug("Vérification capacité préalable ignorée pour expédition #{}: {}", request.shipmentId(), ex.getMessage());
        }
        validateCapacity(vehicle, shipment, request.shipmentId());

        // 6. Étape Saga 1 : réserver le véhicule -> IN_USE
        vehicleIntegrationService.updateVehicleStatus(request.vehicleId(), "IN_USE");

        // 7. Étape Saga 2 : passer l'expédition -> ASSIGNED (avec ROLLBACK compensatoire si échec !)
        try {
            shipmentIntegrationService.assignShipment(request.shipmentId());
        } catch (RuntimeException ex) {
            log.warn("Échec shipment-service pour expédition #{} -> déclenchement rollback Saga véhicule #{} vers AVAILABLE",
                    request.shipmentId(), request.vehicleId());
            compensateVehicleRelease(request.vehicleId());
            throw ex;
        }

        // 8. Persistance locale atomique
        driver.setStatus(DriverStatus.ON_DELIVERY);
        driverRepository.save(driver);

        Assignment assignment = Assignment.builder()
                .driverId(request.driverId())
                .vehicleId(request.vehicleId())
                .shipmentId(request.shipmentId())
                .idempotencyKey(cleanKey)
                .status(AssignmentStatus.ACTIVE)
                .notes(request.notes())
                .attemptCount(deliveryAttemptRepository.countByShipmentId(request.shipmentId()))
                .assignedAt(Instant.now())
                .build();

        Assignment saved = assignmentRepository.save(assignment);
        log.info("Affectation #{} créée (chauffeur={}, véhicule={}, expédition={})",
                saved.getId(), saved.getDriverId(), saved.getVehicleId(), saved.getShipmentId());
        return driverMapper.toResponse(saved);
    }

    @Override
    public List<AssignmentResponse> getAllAssignments() {
        return assignmentRepository.findAllByOrderByAssignedAtDesc().stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    public List<AssignmentResponse> getAssignmentsByDriver(Long driverId) {
        if (!driverRepository.existsById(driverId)) {
            throw new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + driverId);
        }
        return assignmentRepository.findByDriverIdOrderByAssignedAtDesc(driverId).stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    public List<AssignmentResponse> getAssignmentsByUserId(Long userId) {
        Driver driver = driverRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucun chauffeur lié au compte utilisateur userId=" + userId));
        return assignmentRepository.findByDriverIdOrderByAssignedAtDesc(driver.getId()).stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public AssignmentResponse completeAssignment(Long id) {
        return completeAssignment(id, false);
    }

    @Override
    @Transactional
    public AssignmentResponse completeAssignment(Long id, boolean podRequired) {
        return completeAssignment(id, podRequired, null);
    }

    @Override
    @Transactional
    public AssignmentResponse completeAssignment(Long id, boolean podRequired, java.math.BigDecimal received) {
        Assignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + id));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Impossible de clôturer l'affectation #" + id + " (statut actuel : " + assignment.getStatus() + ")"
            );
        }

        boolean transfer = false;
        ShipmentDto delivery = null;
        if (assignment.getRoutePlanId() != null) {
            RoutePlan plan = readyPlan(assignment);
            transfer = plan.getDestinationHub() != null;
            ShipmentDto shipment = shipmentIntegrationService.getShipmentById(assignment.getShipmentId());
            delivery = shipment;
            if (!(transfer ? "AT_HUB" : "OUT_FOR_DELIVERY").equals(shipment.status())
                    && !(!transfer && "DELIVERED".equals(shipment.status())))
                throw new BusinessRuleException("Scannez tous les colis avant la cloture");
        }
        if (!transfer && podRequired
                && !deliveryProofRepository.existsByAssignmentIdAndProofTypeNot(id, ProofType.FAILURE_EVIDENCE)) {
            throw new BusinessRuleException(
                    "Preuve de remise obligatoire avant de clôturer la livraison #" + id + ". Veuillez uploader une preuve (ePOD)."
            );
        }

        if (!transfer && delivery == null) {
            delivery = shipmentIntegrationService.getShipmentById(assignment.getShipmentId());
            if (delivery == null || !Set.of("OUT_FOR_DELIVERY", "DELIVERED").contains(delivery.status()))
                throw new BusinessRuleException("Mise en livraison requise avant clôture");
        }
        if (!transfer && !"PREPAID".equals(delivery.paymentMode()) && !"COD".equals(delivery.paymentMode()))
            throw new BusinessRuleException("Mode de paiement inconnu");
        if (!transfer && "COD".equals(delivery.paymentMode())) {
            if ("PAID".equalsIgnoreCase(delivery.paymentStatus())) {
                log.info("Expédition COD #{} déjà payée en ligne : aucun encaissement chauffeur requis", delivery.id());
            } else {
                if (received == null || delivery.codAmount() == null || delivery.codAmount().compareTo(received) != 0)
                    throw new BusinessRuleException("Confirmez le montant exact encaissé avant livraison");
                billing.confirm(new com.smartlogistics.driver.client.BillingClient.Receipt(
                        delivery.trackingCode(), delivery.id(), assignment.getDriverId(), delivery.codAmount()));
            }
        }
        if (!transfer && delivery != null && !"DELIVERED".equals(delivery.status())
                && shipmentIntegrationService.updateShipmentStatus(assignment.getShipmentId(), "DELIVERED") == null)
            throw new BusinessRuleException("Synchronisation de livraison impossible");
        if (lastMission(assignment)) {
            compensateVehicleRelease(assignment.getVehicleId());

            Driver driver = driverRepository.findById(assignment.getDriverId())
                    .orElseThrow(() -> new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + assignment.getDriverId()));
            driver.setStatus(DriverStatus.AVAILABLE);
            driverRepository.save(driver);
        }

        assignment.setStatus(AssignmentStatus.COMPLETED);
        assignment.setCompletedAt(Instant.now());

        Assignment saved = assignmentRepository.save(assignment);
        log.info("Mission #{} terminee", saved.getId());
        return driverMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public DeliveryAttemptResponse failAssignment(Long id, FailDeliveryRequest request) {
        Assignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + id));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Impossible de signaler un échec sur l'affectation #" + id + " (statut actuel : " + assignment.getStatus() + ")"
            );
        }

        if (assignment.getRoutePlanId() != null) {
            readyPlan(assignment);
            var current = shipmentIntegrationService.getShipmentById(assignment.getShipmentId());
            if (assignment.getDestinationHub() != null || current == null || !"OUT_FOR_DELIVERY".equals(current.status()))
                throw new BusinessRuleException("Un échec requiert une présentation au destinataire. Signalez un incident de transport.");
        }
        int attemptNumber = deliveryAttemptRepository.countByShipmentId(assignment.getShipmentId()) + 1;
        boolean forceRts = request.failureReason() == FailureReason.REFUSED
                || attemptNumber >= DeliveryAttempt.DEFAULT_MAX_ATTEMPTS;
        NextAction nextAction = forceRts ? NextAction.RETURN_TO_SENDER : switch (request.failureReason()) {
            case INVALID_ADDRESS -> NextAction.ADDRESS_REVIEW;
            case DAMAGED -> NextAction.DAMAGE_REVIEW;
            default -> NextAction.REATTEMPT_NEXT_DAY;
        };
        LocalDate rescheduledDate = null;
        if (nextAction == NextAction.REATTEMPT_NEXT_DAY) {
            if (request.failureReason() == FailureReason.COD_UNAVAILABLE && request.rescheduledDate() == null)
                throw new BusinessRuleException("Indiquez la date convenue pour le paiement");
            rescheduledDate = request.rescheduledDate() == null ? LocalDate.now().plusDays(1) : request.rescheduledDate();
            if (rescheduledDate.isBefore(LocalDate.now()))
                throw new BusinessRuleException("La date de reprise est passée");
        }

        DeliveryAttempt attempt = DeliveryAttempt.builder()
                .assignmentId(assignment.getId())
                .shipmentId(assignment.getShipmentId())
                .attemptNumber(attemptNumber)
                .maxAttempts(DeliveryAttempt.DEFAULT_MAX_ATTEMPTS)
                .outcome("FAILED")
                .failureReason(request.failureReason())
                .failureNotes(request.failureNotes())
                .evidencePhotoKey(request.evidencePhotoKey())
                // No routing decision until a blocked delivery has been reviewed.
                .nextAction(rescheduledDate != null || forceRts ? nextAction : null)
                .rescheduledDate(rescheduledDate)
                .occurredAt(Instant.now())
                .build();
        DeliveryAttempt savedAttempt = deliveryAttemptRepository.save(attempt);

        // Synchroniser le statut vers shipment-service : ne jamais marquer RETURNED
        // avant le retour physique du colis au dépôt / à l'expéditeur
        var updated = forceRts
                ? shipmentIntegrationService.updateShipmentStatus(assignment.getShipmentId(), "RETURN_IN_PROGRESS")
                : shipmentIntegrationService.recordFailure(assignment.getShipmentId(), request.failureReason().name(), rescheduledDate);
        if (updated == null || !(forceRts ? "RETURN_IN_PROGRESS" : "FAILED").equals(updated.status()))
            throw new BusinessRuleException("Echec non synchronise avec le service expeditions");

        // Libérer le véhicule et le chauffeur pour qu'ils ne restent pas bloqués
        if (lastMission(assignment)) {
            compensateVehicleRelease(assignment.getVehicleId());
            driverRepository.findById(assignment.getDriverId()).ifPresent(driver -> {
                driver.setStatus(DriverStatus.AVAILABLE);
                driverRepository.save(driver);
            });
        }

        assignment.setAttemptCount(attemptNumber);
        assignment.setStatus(forceRts ? AssignmentStatus.RETURN_TO_SENDER : AssignmentStatus.FAILED);
        assignment.setCompletedAt(Instant.now());
        // The attempt keeps the failure history. Preserve the dispatcher’s original instructions.
        assignmentRepository.save(assignment);

        log.info("Affectation #{} en échec (tentative {}/{}, motif={}, action={})",
                id, attemptNumber, DeliveryAttempt.DEFAULT_MAX_ATTEMPTS, request.failureReason(), nextAction);
        return driverMapper.toResponse(savedAttempt);
    }

    @Override
    @Transactional
    public AssignmentResponse cancelAssignment(Long id, String reason) {
        Assignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + id));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Impossible d'annuler l'affectation #" + id + " (statut actuel : " + assignment.getStatus() + ")"
            );
        }

        if (assignment.getRoutePlanId() != null) readyPlan(assignment);
        String releasedStatus = shipmentIntegrationService.releaseAssignment(assignment.getShipmentId());
        if (releasedStatus == null) {
            if (assignment.getRoutePlanId() != null) {
                throw new BusinessRuleException("Annulation mission impossible : échec de libération côté expéditions");
            }
            shipmentIntegrationService.updateShipmentStatus(assignment.getShipmentId(), "CREATED");
        }
        // Libérer le véhicule et le chauffeur
        if (lastMission(assignment)) {
            compensateVehicleRelease(assignment.getVehicleId());
            driverRepository.findById(assignment.getDriverId()).ifPresent(driver -> {
                driver.setStatus(DriverStatus.AVAILABLE);
                driverRepository.save(driver);
            });
        }

        assignment.setStatus(AssignmentStatus.CANCELLED);
        assignment.setCompletedAt(Instant.now());
        String cancelNote = "Annulée" + (reason != null && !reason.isBlank() ? " : " + reason.trim() : "");
        assignment.setNotes(assignment.getNotes() != null && !assignment.getNotes().isBlank()
                ? assignment.getNotes() + " | " + cancelNote
                : cancelNote);

        Assignment saved = assignmentRepository.save(assignment);
        log.info("Affectation #{} annulée — chauffeur #{} et véhicule #{} libérés",
                saved.getId(), saved.getDriverId(), saved.getVehicleId());
        return driverMapper.toResponse(saved);
    }

    @Override
    public List<DeliveryAttemptResponse> getDeliveryAttempts(Long assignmentId) {
        if (!assignmentRepository.existsById(assignmentId)) {
            throw new ResourceNotFoundException("Affectation introuvable avec l'id : " + assignmentId);
        }
        return deliveryAttemptRepository.findByAssignmentIdOrderByAttemptNumberAsc(assignmentId).stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public AssignmentResponse reassignAssignment(Long id, ReassignRequest request) {
        Assignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + id));

        if (assignment.getRoutePlanId() != null) throw new BusinessRuleException("Reaffectation individuelle interdite en tournee");
        if (assignment.getStatus() != AssignmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Impossible de réaffecter une mission non active (statut actuel : " + assignment.getStatus() + ")"
            );
        }

        Long oldDriverId = assignment.getDriverId();
        Long oldVehicleId = assignment.getVehicleId();

        Driver newDriver = driverRepository.findById(request.newDriverId())
                .orElseThrow(() -> new ResourceNotFoundException("Nouveau chauffeur introuvable avec l'id : " + request.newDriverId()));
        validateDriverEligibility(newDriver, oldDriverId);

        VehicleDto newVehicle = vehicleIntegrationService.getVehicleById(request.newVehicleId());
        if (!request.newVehicleId().equals(oldVehicleId) && (newVehicle == null || !newVehicle.isAvailable())) {
            throw new BusinessRuleException("Le nouveau véhicule #" + request.newVehicleId() + " n'est pas disponible");
        }
        if (newVehicle != null && !newDriver.canDriveVehicleType(newVehicle.type())) {
            throw new BusinessRuleException(
                    "Le nouveau chauffeur '" + newDriver.getFullName() + "' n'est pas habilité à conduire un véhicule de type " + newVehicle.type()
            );
        }

        // Réserver le nouveau véhicule si différent et libérer l'ancien
        if (!request.newVehicleId().equals(oldVehicleId)) {
            vehicleIntegrationService.updateVehicleStatus(request.newVehicleId(), "IN_USE");
            compensateVehicleRelease(oldVehicleId);
        }

        // Mettre à jour les statuts des chauffeurs
        if (!request.newDriverId().equals(oldDriverId)) {
            driverRepository.findById(oldDriverId).ifPresent(oldDriver -> {
                oldDriver.setStatus(DriverStatus.AVAILABLE);
                driverRepository.save(oldDriver);
            });
            newDriver.setStatus(DriverStatus.ON_DELIVERY);
            driverRepository.save(newDriver);
        }

        assignment.setDriverId(request.newDriverId());
        assignment.setVehicleId(request.newVehicleId());
        String reassignNote = "Réaffectation urgence (" + oldDriverId + "/" + oldVehicleId
                + " -> " + request.newDriverId() + "/" + request.newVehicleId() + ")"
                + (request.reason() != null && !request.reason().isBlank() ? ": " + request.reason() : "");
        assignment.setNotes(assignment.getNotes() != null && !assignment.getNotes().isBlank()
                ? assignment.getNotes() + " | " + reassignNote
                : reassignNote);

        Assignment saved = assignmentRepository.save(assignment);
        log.info("Affectation #{} réaffectée: driver {}->{}, vehicle {}->{}",
                saved.getId(), oldDriverId, request.newDriverId(), oldVehicleId, request.newVehicleId());
        return driverMapper.toResponse(saved);
    }

    VehicleDto eligibleVehicle(Driver driver, Long vehicleId) {
        VehicleDto vehicle = vehicleIntegrationService.getVehicleById(vehicleId);
        if (vehicle == null || !vehicle.isAvailable()) {
            String currentStatus = vehicle != null ? vehicle.status() : "INCONNU";
            throw new BusinessRuleException(
                    "Le véhicule #" + vehicleId + " n'est pas disponible (statut actuel : " + currentStatus + ")"
            );
        }

        // 3b. Vérification conformité documentaire véhicule (si l'endpoint compliance-status répond)
        VehicleComplianceDto compliance = vehicleIntegrationService.getVehicleComplianceStatus(vehicleId);
        if (compliance != null && !compliance.compliant()) {
            throw new BusinessRuleException(
                    "Le véhicule #" + vehicleId + " n'est pas conforme : "
                            + (compliance.reason() != null ? compliance.reason() : "document expiré ou manquant")
            );
        }

        // 4. Vérification compatibilité permis <-> type véhicule
        if (!driver.canDriveVehicleType(vehicle.type())) {
            throw new BusinessRuleException(
                    "Le chauffeur '" + driver.getFullName() + "' (permis "
                            + (driver.getLicenseClasses() != null ? driver.getLicenseClasses() : driver.getLicenseCategory())
                            + ") n'est pas habilité à conduire un véhicule de type " + vehicle.type()
            );
        }

        return vehicle;
    }

    void validateDriverEligibility(Driver driver, Long allowedCurrentDriverId) {
        boolean isSameDriver = allowedCurrentDriverId != null && allowedCurrentDriverId.equals(driver.getId());
        if (!isSameDriver && driver.getStatus() != DriverStatus.AVAILABLE) {
            throw new BusinessRuleException(
                    "Le chauffeur '" + driver.getFullName() + "' n'est pas disponible (statut actuel : " + driver.getStatus() + ")"
            );
        }
        if (driver.isLicenseExpired()) {
            throw new BusinessRuleException(
                    "Le permis du chauffeur '" + driver.getFullName() + "' est expiré depuis le " + driver.getLicenseExpiryDate()
            );
        }
        int maxDriving = driver.getMaxDailyDrivingMinutes() != null
                ? driver.getMaxDailyDrivingMinutes()
                : Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        int usedToday = (driverShiftService != null && driver.getId() != null)
                ? driverShiftService.computeTodayDrivingMinutes(driver.getId())
                : (driver.getUsedDrivingMinutesToday() != null ? driver.getUsedDrivingMinutesToday() : 0);
        if (maxDriving - usedToday <= 0) {
            throw new BusinessRuleException(
                    "Le chauffeur '" + driver.getFullName() + "' a épuisé son temps de conduite journalier (HOS)"
            );
        }
    }

    private void validateCapacity(VehicleDto vehicle, ShipmentDto shipment, Long shipmentId) {
        if (shipment == null || vehicle == null) {
            return;
        }
        if (shipment.totalWeightKg() != null && vehicle.maxWeightKg() != null
                && shipment.totalWeightKg() > vehicle.maxWeightKg()) {
            throw new BusinessRuleException(
                    "Capacité poids insuffisante : l'expédition #" + shipmentId + " pèse "
                            + shipment.totalWeightKg() + " kg mais le véhicule #" + vehicle.id()
                            + " supporte max " + vehicle.maxWeightKg() + " kg"
            );
        }
        if (shipment.totalVolumeM3() != null && vehicle.maxVolumeM3() != null
                && shipment.totalVolumeM3() > vehicle.maxVolumeM3()) {
            throw new BusinessRuleException(
                    "Capacité volume insuffisante : l'expédition #" + shipmentId + " fait "
                            + shipment.totalVolumeM3() + " m³ mais le véhicule #" + vehicle.id()
                            + " supporte max " + vehicle.maxVolumeM3() + " m³"
            );
        }
    }

    private void compensateVehicleRelease(Long vehicleId) {
        try {
            vehicleIntegrationService.updateVehicleStatus(vehicleId, "AVAILABLE");
            log.info("Compensation Saga réussie : véhicule #{} remis à AVAILABLE", vehicleId);
        } catch (RuntimeException compensationEx) {
            log.error("Échec de compensation Saga pour véhicule #{} : {}", vehicleId, compensationEx.getMessage());
        }
    }

    @Override
    @Transactional
    public DeliveryProofResponse uploadDeliveryProof(
            Long assignmentId,
            MultipartFile file,
            ProofType proofType,
            String recipientName
    ) {
        return uploadDeliveryProof(assignmentId, file, proofType, recipientName, null, null);
    }

    @Override
    @Transactional
    public DeliveryProofResponse uploadDeliveryProof(
            Long assignmentId,
            MultipartFile file,
            ProofType proofType,
            String recipientName,
            Double capturedLat,
            Double capturedLng
    ) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + assignmentId));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE)
            throw new BusinessRuleException("Mission inactive");
        if (proofType == ProofType.OTP_PIN)
            throw new BusinessRuleException("La preuve OTP exige une validation du code");
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Le fichier image du colis est obligatoire.");
        }
        if (file.getSize() > MAX_POD_FILE_SIZE_BYTES) {
            throw new BusinessRuleException("L'image ne doit pas dépasser 5 Mo.");
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        if (!ALLOWED_IMAGE_TYPES.contains(contentType)) {
            throw new BusinessRuleException(
                    "Format de fichier non autorisé (" + contentType + "). Utilisez JPG, PNG ou WEBP."
            );
        }

        String originalName = file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()
                ? Paths.get(file.getOriginalFilename()).getFileName().toString()
                : "colis-proof.jpg";
        String ext = originalName.contains(".")
                ? originalName.substring(originalName.lastIndexOf('.')).replaceAll("[^a-zA-Z0-9.]", "")
                : ".jpg";
        String storedFilename = "assignment-" + assignmentId + "-" + UUID.randomUUID() + ext;

        try {
            byte[] bytes = file.getBytes();
            boolean storedInMinio = podStorageService != null
                    && podStorageService.storeInMinio(storedFilename, bytes, contentType);
            String storagePath;
            if (storedInMinio) {
                storagePath = "minio://" + storedFilename;
            } else {
                Path dir = Paths.get(podUploadDir).toAbsolutePath().normalize();
                Files.createDirectories(dir);
                Path target = dir.resolve(storedFilename).normalize();
                if (!target.startsWith(dir)) {
                    throw new BusinessRuleException("Chemin de stockage invalide.");
                }
                Files.write(target, bytes);
                storagePath = target.toString();
            }

            DeliveryProof proof = DeliveryProof.builder()
                    .assignmentId(assignment.getId())
                    .shipmentId(assignment.getShipmentId())
                    .driverId(assignment.getDriverId())
                    .proofType(proofType != null ? proofType : ProofType.PHOTO)
                    .recipientName(recipientName != null && !recipientName.isBlank() ? recipientName.trim() : null)
                    .originalFilename(originalName)
                    .contentType(contentType)
                    .fileSizeBytes(file.getSize())
                    .storagePath(storagePath)
                    .storageKey(storedFilename)
                    .capturedLat(capturedLat)
                    .capturedLng(capturedLng)
                    .capturedAt(Instant.now())
                    .build();

            DeliveryProof saved = deliveryProofRepository.save(proof);
            log.info("Preuve de livraison (ePOD #{}) enregistrée pour affectation #{} (minio={})",
                    saved.getId(), assignmentId, storedInMinio);
            return driverMapper.toResponse(saved);
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible d'enregistrer la photo du colis sur le serveur.", ex);
        }
    }

    @Override
    @Transactional
    public OtpStatusResponse sendDeliveryOtp(Long assignmentId, SendOtpRequest request) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + assignmentId));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Impossible d'envoyer un OTP sur l'affectation #" + assignmentId
                            + " (statut actuel : " + assignment.getStatus() + ")"
            );
        }

        Instant now = Instant.now();
        if (assignment.getOtpExpiresAt() != null && assignment.getOtpExpiresAt().isAfter(now.plusSeconds(840)))
            throw new BusinessRuleException("Attendez une minute avant un nouvel envoi");
        String recipient = shipmentIntegrationService.recipient(assignment.getShipmentId());
        if (recipient == null || recipient.isBlank())
            throw new BusinessRuleException("Aucun contact destinataire enregistré. Utilisez une autre preuve.");
        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        assignment.setOtpHash(passwordEncoder.encode(code));
        assignment.setOtpAttempts(0);
        assignment.setOtpExpiresAt(Instant.now().plus(java.time.Duration.ofMinutes(15)));
        assignmentRepository.save(assignment);

        boolean mailed = otpMailService != null
                && otpMailService.sendDeliveryOtp(recipient, assignmentId, assignment.getShipmentId(), code);
        if (!mailed) throw new BusinessRuleException("Envoi impossible, aucun nouveau code activé");
        return new OtpStatusResponse(assignmentId, true, false, 0, MAX_OTP_ATTEMPTS, "Code envoyé au destinataire enregistré");
    }

    @Override
    @Transactional
    public OtpStatusResponse verifyDeliveryOtp(Long assignmentId, VerifyOtpRequest request) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'id : " + assignmentId));

        if (assignment.getStatus() != AssignmentStatus.ACTIVE) throw new BusinessRuleException("Mission inactive");
        if (assignment.getOtpHash() == null || assignment.getOtpHash().isBlank()) {
            throw new BusinessRuleException("Aucun code OTP actif pour cette mission. Veuillez d'abord envoyer un code.");
        }
        if (assignment.getOtpExpiresAt() == null || !Instant.now().isBefore(assignment.getOtpExpiresAt())) {
            assignment.setOtpHash(null);
            assignment.setOtpAttempts(0);
            assignment.setOtpExpiresAt(null);
            assignmentRepository.save(assignment);
            throw new BusinessRuleException("Code OTP expiré. Veuillez demander un nouveau code.");
        }

        int currentAttempts = assignment.getOtpAttempts() != null ? assignment.getOtpAttempts() : 0;
        if (currentAttempts >= MAX_OTP_ATTEMPTS) {
            throw new BusinessRuleException("Nombre maximal de tentatives OTP atteint (" + MAX_OTP_ATTEMPTS + "). Demandez un nouveau code.");
        }

        if (!passwordEncoder.matches(request.code(), assignment.getOtpHash())) {
            int updatedAttempts = currentAttempts + 1;
            assignment.setOtpAttempts(updatedAttempts);
            assignmentRepository.save(assignment);
            return new OtpStatusResponse(
                    assignmentId,
                    true,
                    false,
                    updatedAttempts,
                    MAX_OTP_ATTEMPTS,
                    "Code OTP invalide (" + updatedAttempts + "/" + MAX_OTP_ATTEMPTS + ")"
            );
        }

        // OTP valide : on enregistre une preuve OTP_PIN et on efface le hash
        assignment.setOtpHash(null);
        assignment.setOtpAttempts(0);
        assignment.setOtpExpiresAt(null);
        assignmentRepository.save(assignment);

        DeliveryProof otpProof = DeliveryProof.builder()
                .assignmentId(assignment.getId())
                .shipmentId(assignment.getShipmentId())
                .driverId(assignment.getDriverId())
                .proofType(ProofType.OTP_PIN)
                .recipientName(request.recipientName() != null && !request.recipientName().isBlank()
                        ? request.recipientName().trim() : null)
                .originalFilename("otp-verified.txt")
                .contentType("text/plain")
                .fileSizeBytes(0L)
                .storagePath("otp://verified")
                .storageKey("otp-" + assignmentId + "-" + UUID.randomUUID())
                .capturedAt(Instant.now())
                .build();
        deliveryProofRepository.save(otpProof);

        return new OtpStatusResponse(
                assignmentId,
                true,
                true,
                currentAttempts,
                MAX_OTP_ATTEMPTS,
                "Code OTP validé. Preuve de livraison OTP_PIN enregistrée."
        );
    }

    @Override
    public List<DeliveryProofResponse> getDeliveryProofs(Long assignmentId) {
        if (!assignmentRepository.existsById(assignmentId)) {
            throw new ResourceNotFoundException("Affectation introuvable avec l'id : " + assignmentId);
        }
        return deliveryProofRepository.findByAssignmentIdOrderByCapturedAtDesc(assignmentId).stream()
                .map(driverMapper::toResponse)
                .toList();
    }

    @Override
    public ProofFilePayload loadProofFile(Long assignmentId, Long proofId) {
        DeliveryProof proof = deliveryProofRepository.findByIdAndAssignmentId(proofId, assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Preuve de livraison #" + proofId + " introuvable pour l'affectation #" + assignmentId
                ));
        try {
            byte[] bytes = null;
            if (proof.getStoragePath() != null && proof.getStoragePath().startsWith("minio://")
                    && podStorageService != null) {
                bytes = podStorageService.loadFromMinio(proof.getStorageKey());
            }
            if (bytes == null) {
                bytes = Files.readAllBytes(Paths.get(proof.getStoragePath()));
            }
            return new ProofFilePayload(
                    new ByteArrayResource(bytes),
                    proof.getContentType(),
                    proof.getOriginalFilename()
            );
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Fichier image introuvable pour la preuve #" + proofId);
        }
    }

    @Override
    @Transactional
    public ReconcileResult reconcileStaleAssignments() {
        int completed = 0;
        int cancelled = 0;
        int releasedDrivers = 0;

        for (Assignment assignment : assignmentRepository.findByStatus(AssignmentStatus.ACTIVE)) {
            ShipmentDto shipment;
            try {
                shipment = shipmentIntegrationService.getShipmentById(assignment.getShipmentId());
            } catch (RuntimeException ex) {
                log.warn("Réconciliation ignorée pour mission #{} (expédition #{}) : {}",
                        assignment.getId(), assignment.getShipmentId(), ex.getMessage());
                continue;
            }
            if (shipment == null || shipment.status() == null) {
                continue;
            }
            AssignmentStatus targetStatus;
            if ("DELIVERED".equals(shipment.status())) {
                targetStatus = AssignmentStatus.COMPLETED;
            } else if ("CANCELLED".equals(shipment.status()) || "RETURNED".equals(shipment.status())) {
                targetStatus = AssignmentStatus.CANCELLED;
            } else {
                continue;
            }

            boolean isLast = lastMission(assignment);
            assignment.setStatus(targetStatus);
            assignment.setCompletedAt(Instant.now());
            String syncNote = "Synchronisation automatique : expédition " + shipment.status();
            assignment.setNotes(assignment.getNotes() != null && !assignment.getNotes().isBlank()
                    ? assignment.getNotes() + " | " + syncNote
                    : syncNote);
            assignmentRepository.save(assignment);

            if (targetStatus == AssignmentStatus.COMPLETED) {
                completed++;
            } else {
                cancelled++;
            }

            if (isLast) {
                compensateVehicleRelease(assignment.getVehicleId());
                if (!assignmentRepository.existsByDriverIdAndStatus(assignment.getDriverId(), AssignmentStatus.ACTIVE)) {
                    Driver driver = driverRepository.findById(assignment.getDriverId()).orElse(null);
                    if (driver != null && driver.getStatus() == DriverStatus.ON_DELIVERY) {
                        driver.setStatus(DriverStatus.AVAILABLE);
                        driverRepository.save(driver);
                        releasedDrivers++;
                    }
                }
            }
        }

        for (Driver driver : driverRepository.findByStatus(DriverStatus.ON_DELIVERY)) {
            if (!assignmentRepository.existsByDriverIdAndStatus(driver.getId(), AssignmentStatus.ACTIVE)) {
                driver.setStatus(DriverStatus.AVAILABLE);
                driverRepository.save(driver);
                releasedDrivers++;
            }
        }

        if (completed + cancelled + releasedDrivers > 0) {
            log.info("Réconciliation missions terminée : completed={}, cancelled={}, releasedDrivers={}",
                    completed, cancelled, releasedDrivers);
        }
        return new ReconcileResult(completed, cancelled, releasedDrivers);
    }
}
