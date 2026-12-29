package com.smartlogistics.driver.dto;

import com.smartlogistics.driver.entity.DutyStatus;
import com.smartlogistics.driver.entity.ShiftStatus;

import java.time.Instant;
import java.util.List;

public record DriverShiftResponse(
        Long id,
        Long driverId,
        Instant clockInAt,
        Instant clockOutAt,
        ShiftStatus status,
        List<DutyStatusLogItem> logs
) {
    public record DutyStatusLogItem(
            Long id,
            DutyStatus dutyStatus,
            Instant startedAt,
            Instant endedAt
    ) {
    }
}
