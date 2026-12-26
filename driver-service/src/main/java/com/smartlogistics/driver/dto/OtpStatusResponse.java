package com.smartlogistics.driver.dto;

public record OtpStatusResponse(
        Long assignmentId,
        boolean sent,
        boolean verified,
        int attemptsUsed,
        int maxAttempts,
        String message
) {
}
