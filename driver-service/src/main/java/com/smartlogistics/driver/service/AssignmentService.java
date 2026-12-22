package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.AssignmentRequest;
import com.smartlogistics.driver.dto.AssignmentResponse;

import java.util.List;

public interface AssignmentService {

    AssignmentResponse createAssignment(AssignmentRequest request);

    List<AssignmentResponse> getAllAssignments();

    List<AssignmentResponse> getAssignmentsByDriver(Long driverId);

    AssignmentResponse completeAssignment(Long id);
}
