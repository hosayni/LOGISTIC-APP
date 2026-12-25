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

    AssignmentResponse completeAssignment(Long id);

    AssignmentResponse completeAssignment(Long id, boolean podRequired);

    DeliveryAttemptResponse failAssignment(Long id, FailDeliveryRequest request);

    List<DeliveryAttemptResponse> getDeliveryAttempts(Long assignmentId);

    AssignmentResponse reassignAssignment(Long id, ReassignRequest request);

    DeliveryProofResponse uploadDeliveryProof(
            Long assignmentId,
            MultipartFile file,
            ProofType proofType,
            String recipientName
    );

    List<DeliveryProofResponse> getDeliveryProofs(Long assignmentId);

    ProofFilePayload loadProofFile(Long assignmentId, Long proofId);

    record ProofFilePayload(Resource resource, String contentType, String filename) {
    }
}
