package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.DeliveryProof;
import com.smartlogistics.driver.entity.ProofType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeliveryProofRepository extends JpaRepository<DeliveryProof, Long> {

    List<DeliveryProof> findByAssignmentIdOrderByCapturedAtDesc(Long assignmentId);

    Optional<DeliveryProof> findByIdAndAssignmentId(Long id, Long assignmentId);

    boolean existsByAssignmentId(Long assignmentId);

    boolean existsByAssignmentIdAndProofType(Long assignmentId, ProofType proofType);

    boolean existsByAssignmentIdAndProofTypeNot(Long assignmentId, ProofType proofType);
}
