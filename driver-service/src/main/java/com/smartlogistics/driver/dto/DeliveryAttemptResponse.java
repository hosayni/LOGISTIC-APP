package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.FailureReason;
import com.smartlogistics.driver.entity.NextAction;

import java.time.Instant;
import java.time.LocalDate;

public record DeliveryAttemptResponse(
        Long id,
        Long assignmentId,
        Long shipmentId,
        Integer attemptNumber,
        Integer maxAttempts,
        String outcome,
        FailureReason failureReason,
        String failureNotes,
        String evidencePhotoKey,
        NextAction nextAction,
        LocalDate rescheduledDate,
        Instant occurredAt
) {
}
