package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.DutyStatus;
import jakarta.validation.constraints.NotNull;

public record DutyStatusUpdateRequest(
        @NotNull(message = "Le statut de service (DRIVING, BREAK, ON_DUTY, OFF_DUTY) est obligatoire")
        DutyStatus dutyStatus
) {
}
