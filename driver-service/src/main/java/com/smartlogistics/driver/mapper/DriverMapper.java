package com.smartlogistics.driver.mapper;

import com.smartlogistics.driver.dto.AssignmentResponse;
import com.smartlogistics.driver.dto.DeliveryAttemptResponse;
import com.smartlogistics.driver.dto.DeliveryProofResponse;
import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.entity.Assignment;
import com.smartlogistics.driver.entity.DeliveryAttempt;
import com.smartlogistics.driver.entity.DeliveryProof;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import org.springframework.stereotype.Component;

@Component
public class DriverMapper {

    public Driver toEntity(DriverRequest request) {
        String category = request.licenseCategory().trim().toUpperCase();
        String classes = (request.licenseClasses() != null && !request.licenseClasses().isBlank())
                ? request.licenseClasses().trim().toUpperCase()
                : category;
        return Driver.builder()
                .userId(request.userId())
                .fullName(request.fullName().trim())
                .email(request.email().trim().toLowerCase())
                .phone(request.phone().trim())
                .licenseNumber(request.licenseNumber().trim().toUpperCase())
                .licenseCategory(category)
                .licenseClasses(classes)
                .licenseExpiryDate(request.licenseExpiryDate())
                .maxDailyDrivingMinutes(request.maxDailyDrivingMinutes() != null
                        ? request.maxDailyDrivingMinutes()
                        : Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES)
                .usedDrivingMinutesToday(request.usedDrivingMinutesToday() != null
                        ? request.usedDrivingMinutesToday()
                        : 0)
                .status(request.status() != null ? request.status() : DriverStatus.AVAILABLE)
                .build();
    }

    public void updateEntity(Driver driver, DriverRequest request) {
        String category = request.licenseCategory().trim().toUpperCase();
        driver.setFullName(request.fullName().trim());
        driver.setEmail(request.email().trim().toLowerCase());
        driver.setPhone(request.phone().trim());
        driver.setLicenseNumber(request.licenseNumber().trim().toUpperCase());
        driver.setLicenseCategory(category);
        if (request.userId() != null) {
            driver.setUserId(request.userId());
        }
        if (request.licenseClasses() != null && !request.licenseClasses().isBlank()) {
            driver.setLicenseClasses(request.licenseClasses().trim().toUpperCase());
        } else if (driver.getLicenseClasses() == null || driver.getLicenseClasses().isBlank()) {
            driver.setLicenseClasses(category);
        }
        driver.setLicenseExpiryDate(request.licenseExpiryDate());
        if (request.maxDailyDrivingMinutes() != null) {
            driver.setMaxDailyDrivingMinutes(request.maxDailyDrivingMinutes());
        }
        if (request.usedDrivingMinutesToday() != null) {
            driver.setUsedDrivingMinutesToday(request.usedDrivingMinutesToday());
        }
        if (request.status() != null) {
            driver.setStatus(request.status());
        }
    }

    public DriverResponse toResponse(Driver driver) {
        int max = driver.getMaxDailyDrivingMinutes() != null
                ? driver.getMaxDailyDrivingMinutes()
                : Driver.DEFAULT_MAX_DAILY_DRIVING_MINUTES;
        int used = driver.getUsedDrivingMinutesToday() != null
                ? driver.getUsedDrivingMinutesToday()
                : 0;
        return new DriverResponse(
                driver.getId(),
                driver.getUserId(),
                driver.getFullName(),
                driver.getEmail(),
                driver.getPhone(),
                driver.getLicenseNumber(),
                driver.getLicenseCategory(),
                driver.getLicenseClasses(),
                driver.getLicenseExpiryDate(),
                driver.isLicenseExpired(),
                max,
                used,
                driver.getRemainingDrivingMinutes(),
                driver.getStatus(),
                driver.getCreatedAt(),
                driver.getUpdatedAt()
        );
    }

    public AssignmentResponse toResponse(Assignment assignment) {
        return new AssignmentResponse(
                assignment.getId(),
                assignment.getDriverId(),
                assignment.getVehicleId(),
                assignment.getShipmentId(),
                assignment.getRoutePlanId(),
                assignment.getStopNumber(),
                assignment.getOriginHub(),
                assignment.getDestinationHub(),
                assignment.getIdempotencyKey(),
                assignment.getStatus(),
                assignment.getNotes(),
                assignment.getAttemptCount() != null ? assignment.getAttemptCount() : 0,
                assignment.getAssignedAt(),
                assignment.getCompletedAt()
        );
    }

    public DeliveryAttemptResponse toResponse(DeliveryAttempt attempt) {
        return new DeliveryAttemptResponse(
                attempt.getId(),
                attempt.getAssignmentId(),
                attempt.getShipmentId(),
                attempt.getAttemptNumber(),
                attempt.getMaxAttempts(),
                attempt.getOutcome(),
                attempt.getFailureReason(),
                attempt.getFailureNotes(),
                attempt.getEvidencePhotoKey(),
                attempt.actionForDisplay(),
                attempt.getRescheduledDate(),
                attempt.getOccurredAt()
        );
    }

    public DeliveryProofResponse toResponse(DeliveryProof proof) {
        return new DeliveryProofResponse(
                proof.getId(),
                proof.getAssignmentId(),
                proof.getShipmentId(),
                proof.getDriverId(),
                proof.getProofType(),
                proof.getRecipientName(),
                proof.getOriginalFilename(),
                proof.getContentType(),
                proof.getFileSizeBytes(),
                proof.getStorageKey(),
                proof.getCapturedLat(),
                proof.getCapturedLng(),
                "/api/assignments/" + proof.getAssignmentId() + "/pod/" + proof.getId() + "/file",
                proof.getCapturedAt()
        );
    }
}
