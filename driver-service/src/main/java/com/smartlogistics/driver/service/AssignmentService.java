package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.*;
import com.smartlogistics.driver.entity.ProofType;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface AssignmentService {

    AssignmentResponse createAssignment(AssignmentRequest request);

    AssignmentResponse createAssignment(AssignmentRequest request, String idempotencyKey);

    List<AssignmentResponse> getAllAssignments();

    List<AssignmentResponse> getAssignmentsByDriver(Long driverId);

    List<AssignmentResponse> getAssignmentsByUserId(Long userId);

    AssignmentResponse completeAssignment(Long id);

    AssignmentResponse completeAssignment(Long id, boolean podRequired, java.math.BigDecimal received);

    AssignmentResponse completeAssignment(Long id, boolean podRequired);

    DeliveryAttemptResponse failAssignment(Long id, FailDeliveryRequest request);

    List<DeliveryAttemptResponse> getDeliveryAttempts(Long assignmentId);

    AssignmentResponse reassignAssignment(Long id, ReassignRequest request);

    AssignmentResponse cancelAssignment(Long id, String reason);

    DeliveryProofResponse uploadDeliveryProof(
            Long assignmentId,
            MultipartFile file,
            ProofType proofType,
            String recipientName
    );

    default DeliveryProofResponse uploadDeliveryProof(
            Long assignmentId,
            MultipartFile file,
            ProofType proofType,
            String recipientName,
            Double capturedLat,
            Double capturedLng
    ) {
        return uploadDeliveryProof(assignmentId, file, proofType, recipientName);
    }

    OtpStatusResponse sendDeliveryOtp(Long assignmentId, SendOtpRequest request);

    OtpStatusResponse verifyDeliveryOtp(Long assignmentId, VerifyOtpRequest request);

    List<DeliveryProofResponse> getDeliveryProofs(Long assignmentId);

    ProofFilePayload loadProofFile(Long assignmentId, Long proofId);

    ReconcileResult reconcileStaleAssignments();

    record ProofFilePayload(Resource resource, String contentType, String filename) {
    }

    record ReconcileResult(int completedAssignments, int cancelledAssignments, int releasedDrivers) {
    }
}
