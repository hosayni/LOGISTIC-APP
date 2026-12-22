package com.smartlogistics.driver.mapper;

import com.smartlogistics.driver.dto.AssignmentResponse;
import com.smartlogistics.driver.dto.DriverRequest;
import com.smartlogistics.driver.dto.DriverResponse;
import com.smartlogistics.driver.entity.Assignment;
import com.smartlogistics.driver.entity.Driver;
import com.smartlogistics.driver.entity.DriverStatus;
import org.springframework.stereotype.Component;

@Component
public class DriverMapper {

    public Driver toEntity(DriverRequest request) {
        return Driver.builder()
                .fullName(request.fullName().trim())
                .email(request.email().trim().toLowerCase())
                .phone(request.phone().trim())
                .licenseNumber(request.licenseNumber().trim().toUpperCase())
                .licenseCategory(request.licenseCategory().trim().toUpperCase())
                .status(request.status() != null ? request.status() : DriverStatus.AVAILABLE)
                .build();
    }

    public void updateEntity(Driver driver, DriverRequest request) {
        driver.setFullName(request.fullName().trim());
        driver.setEmail(request.email().trim().toLowerCase());
        driver.setPhone(request.phone().trim());
        driver.setLicenseNumber(request.licenseNumber().trim().toUpperCase());
        driver.setLicenseCategory(request.licenseCategory().trim().toUpperCase());
        if (request.status() != null) {
            driver.setStatus(request.status());
        }
    }

    public DriverResponse toResponse(Driver driver) {
        return new DriverResponse(
                driver.getId(),
                driver.getFullName(),
                driver.getEmail(),
                driver.getPhone(),
                driver.getLicenseNumber(),
                driver.getLicenseCategory(),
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
                assignment.getStatus(),
                assignment.getNotes(),
                assignment.getAssignedAt(),
                assignment.getCompletedAt()
        );
    }
}
