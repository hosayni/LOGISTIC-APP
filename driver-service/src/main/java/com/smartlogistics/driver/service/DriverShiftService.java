package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.DriverShiftResponse;
import com.smartlogistics.driver.entity.*;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.exception.ResourceNotFoundException;
import com.smartlogistics.driver.repository.DriverRepository;
import com.smartlogistics.driver.repository.DriverShiftRepository;
import com.smartlogistics.driver.repository.DutyStatusLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DriverShiftService {

    private final DriverRepository driverRepository;
    private final DriverShiftRepository driverShiftRepository;
    private final DutyStatusLogRepository dutyStatusLogRepository;

    @Transactional
    public DriverShiftResponse clockIn(Long driverId) {
        if (!driverRepository.existsById(driverId)) {
            throw new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + driverId);
        }
        driverShiftRepository.findFirstByDriverIdAndStatusOrderByClockInAtDesc(driverId, ShiftStatus.ACTIVE)
                .ifPresent(existing -> {
                    throw new BusinessRuleException(
                            "Le chauffeur #" + driverId + " a déjà un shift actif (#" + existing.getId() + ")."
                    );
                });

        Instant now = Instant.now();
        DriverShift shift = driverShiftRepository.save(DriverShift.builder()
                .driverId(driverId)
                .clockInAt(now)
                .status(ShiftStatus.ACTIVE)
                .build());

        DutyStatusLog initialLog = dutyStatusLogRepository.save(DutyStatusLog.builder()
                .shiftId(shift.getId())
                .dutyStatus(DutyStatus.ON_DUTY)
                .startedAt(now)
                .build());

        log.info("Shift #{} ouvert (clock-in) pour chauffeur #{}", shift.getId(), driverId);
        return toResponse(shift, List.of(initialLog));
    }

    @Transactional
    public DriverShiftResponse updateDutyStatus(Long driverId, DutyStatus newStatus) {
        DriverShift shift = driverShiftRepository
                .findFirstByDriverIdAndStatusOrderByClockInAtDesc(driverId, ShiftStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException(
                        "Aucun shift actif pour le chauffeur #" + driverId + ". Veuillez faire clock-in d'abord."
                ));

        Instant now = Instant.now();
        long drivingMinutesAdded = 0;
        List<DutyStatusLog> logs = dutyStatusLogRepository.findByShiftIdOrderByStartedAtAsc(shift.getId());
        for (DutyStatusLog logEntry : logs) {
            if (logEntry.getEndedAt() == null) {
                logEntry.setEndedAt(now);
                dutyStatusLogRepository.save(logEntry);
                if (logEntry.getDutyStatus() == DutyStatus.DRIVING && logEntry.getStartedAt() != null) {
                    drivingMinutesAdded += Math.max(0, Duration.between(logEntry.getStartedAt(), now).toMinutes());
                }
            }
        }
        accumulateDrivingMinutes(driverId, drivingMinutesAdded);

        DutyStatusLog created = dutyStatusLogRepository.save(DutyStatusLog.builder()
                .shiftId(shift.getId())
                .dutyStatus(newStatus)
                .startedAt(now)
                .build());
        logs.add(created);

        log.info("Shift #{} (chauffeur #{}) -> nouveau statut {}", shift.getId(), driverId, newStatus);
        return toResponse(shift, logs);
    }

    @Transactional
    public DriverShiftResponse clockOut(Long driverId) {
        DriverShift shift = driverShiftRepository
                .findFirstByDriverIdAndStatusOrderByClockInAtDesc(driverId, ShiftStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException(
                        "Aucun shift actif à clôturer pour le chauffeur #" + driverId + "."
                ));

        Instant now = Instant.now();
        long drivingMinutesAdded = 0;
        List<DutyStatusLog> logs = dutyStatusLogRepository.findByShiftIdOrderByStartedAtAsc(shift.getId());
        for (DutyStatusLog logEntry : logs) {
            if (logEntry.getEndedAt() == null) {
                logEntry.setEndedAt(now);
                dutyStatusLogRepository.save(logEntry);
                if (logEntry.getDutyStatus() == DutyStatus.DRIVING && logEntry.getStartedAt() != null) {
                    drivingMinutesAdded += Math.max(0, Duration.between(logEntry.getStartedAt(), now).toMinutes());
                }
            }
        }
        accumulateDrivingMinutes(driverId, drivingMinutesAdded);

        shift.setClockOutAt(now);
        shift.setStatus(ShiftStatus.COMPLETED);
        DriverShift saved = driverShiftRepository.save(shift);
        log.info("Shift #{} clôturé (clock-out) pour chauffeur #{}", saved.getId(), driverId);
        return toResponse(saved, logs);
    }

    public List<DriverShiftResponse> getShiftsByDriver(Long driverId) {
        if (!driverRepository.existsById(driverId)) {
            throw new ResourceNotFoundException("Chauffeur introuvable avec l'id : " + driverId);
        }
        return driverShiftRepository.findByDriverIdOrderByClockInAtDesc(driverId).stream()
                .map(shift -> toResponse(shift, dutyStatusLogRepository.findByShiftIdOrderByStartedAtAsc(shift.getId())))
                .toList();
    }

    private void accumulateDrivingMinutes(Long driverId, long addedMinutes) {
        if (addedMinutes <= 0) {
            return;
        }
        driverRepository.findById(driverId).ifPresent(driver -> {
            int current = driver.getUsedDrivingMinutesToday() != null ? driver.getUsedDrivingMinutesToday() : 0;
            driver.setUsedDrivingMinutesToday(current + (int) addedMinutes);
            driverRepository.save(driver);
        });
    }

    private DriverShiftResponse toResponse(DriverShift shift, List<DutyStatusLog> logs) {
        List<DriverShiftResponse.DutyStatusLogItem> items = logs.stream()
                .map(l -> new DriverShiftResponse.DutyStatusLogItem(l.getId(), l.getDutyStatus(), l.getStartedAt(), l.getEndedAt()))
                .toList();
        return new DriverShiftResponse(
                shift.getId(),
                shift.getDriverId(),
                shift.getClockInAt(),
                shift.getClockOutAt(),
                shift.getStatus(),
                items
        );
    }
}
