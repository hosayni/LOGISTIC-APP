package com.smartlogistics.driver.service;

import com.smartlogistics.driver.dto.DriverShiftResponse;
import com.smartlogistics.driver.entity.DriverShift;
import com.smartlogistics.driver.entity.DutyStatus;
import com.smartlogistics.driver.entity.DutyStatusLog;
import com.smartlogistics.driver.entity.ShiftStatus;
import com.smartlogistics.driver.exception.BusinessRuleException;
import com.smartlogistics.driver.repository.DriverRepository;
import com.smartlogistics.driver.repository.DriverShiftRepository;
import com.smartlogistics.driver.repository.DutyStatusLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverShiftServiceTest {

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private DriverShiftRepository driverShiftRepository;

    @Mock
    private DutyStatusLogRepository dutyStatusLogRepository;

    @InjectMocks
    private DriverShiftService driverShiftService;

    @Test
    void clockIn_shouldCreateActiveShiftAndInitialOnDutyLog() {
        when(driverRepository.existsById(1L)).thenReturn(true);
        when(driverShiftRepository.findFirstByDriverIdAndStatusOrderByClockInAtDesc(1L, ShiftStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(driverShiftRepository.save(any(DriverShift.class))).thenAnswer(inv -> {
            DriverShift s = inv.getArgument(0);
            s.setId(10L);
            return s;
        });
        when(dutyStatusLogRepository.save(any(DutyStatusLog.class))).thenAnswer(inv -> {
            DutyStatusLog l = inv.getArgument(0);
            l.setId(100L);
            return l;
        });

        DriverShiftResponse res = driverShiftService.clockIn(1L);

        assertThat(res.id()).isEqualTo(10L);
        assertThat(res.status()).isEqualTo(ShiftStatus.ACTIVE);
        assertThat(res.logs()).hasSize(1);
        assertThat(res.logs().get(0).dutyStatus()).isEqualTo(DutyStatus.ON_DUTY);
    }

    @Test
    void clockIn_shouldRejectWhenShiftAlreadyActive() {
        when(driverRepository.existsById(1L)).thenReturn(true);
        when(driverShiftRepository.findFirstByDriverIdAndStatusOrderByClockInAtDesc(1L, ShiftStatus.ACTIVE))
                .thenReturn(Optional.of(DriverShift.builder().id(9L).driverId(1L).status(ShiftStatus.ACTIVE).build()));

        assertThatThrownBy(() -> driverShiftService.clockIn(1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("shift actif");
    }

    @Test
    void updateDutyStatus_shouldClosePreviousLogAndCreateNewLog() {
        DriverShift shift = DriverShift.builder().id(10L).driverId(1L).status(ShiftStatus.ACTIVE).clockInAt(Instant.now()).build();
        DutyStatusLog existing = DutyStatusLog.builder().id(1L).shiftId(10L).dutyStatus(DutyStatus.ON_DUTY).startedAt(Instant.now()).build();

        when(driverShiftRepository.findFirstByDriverIdAndStatusOrderByClockInAtDesc(1L, ShiftStatus.ACTIVE))
                .thenReturn(Optional.of(shift));
        when(dutyStatusLogRepository.findByShiftIdOrderByStartedAtAsc(10L))
                .thenReturn(new ArrayList<>(List.of(existing)));
        when(dutyStatusLogRepository.save(any(DutyStatusLog.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverShiftResponse res = driverShiftService.updateDutyStatus(1L, DutyStatus.DRIVING);

        assertThat(existing.getEndedAt()).isNotNull();
        assertThat(res.logs()).hasSize(2);
        assertThat(res.logs().get(1).dutyStatus()).isEqualTo(DutyStatus.DRIVING);
    }

    @Test
    void clockOut_shouldCompleteShiftAndCloseOpenLogs() {
        DriverShift shift = DriverShift.builder().id(10L).driverId(1L).status(ShiftStatus.ACTIVE).clockInAt(Instant.now()).build();
        DutyStatusLog driving = DutyStatusLog.builder().id(2L).shiftId(10L).dutyStatus(DutyStatus.DRIVING).startedAt(Instant.now()).build();

        when(driverShiftRepository.findFirstByDriverIdAndStatusOrderByClockInAtDesc(1L, ShiftStatus.ACTIVE))
                .thenReturn(Optional.of(shift));
        when(dutyStatusLogRepository.findByShiftIdOrderByStartedAtAsc(10L))
                .thenReturn(List.of(driving));
        when(dutyStatusLogRepository.save(any(DutyStatusLog.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverShiftRepository.save(any(DriverShift.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverShiftResponse res = driverShiftService.clockOut(1L);

        assertThat(res.status()).isEqualTo(ShiftStatus.COMPLETED);
        assertThat(res.clockOutAt()).isNotNull();
        assertThat(driving.getEndedAt()).isNotNull();
    }

    @Test
    void computeTodayDrivingMinutes_shouldResetToZeroWhenOnlyYesterdayShiftsExist() {
        when(driverShiftRepository.findByDriverIdAndClockInAtGreaterThanEqual(eq(1L), any(Instant.class)))
                .thenReturn(List.of());

        int todayMinutes = driverShiftService.computeTodayDrivingMinutes(1L);

        assertThat(todayMinutes).isZero();
        verifyNoInteractions(dutyStatusLogRepository);
    }

    @Test
    void computeTodayDrivingMinutes_shouldSumCompletedAndOpenDrivingLogsForToday() {
        Instant now = Instant.now();
        DriverShift todayShift = DriverShift.builder().id(20L).driverId(1L).clockInAt(now.minusSeconds(7200)).build();
        DutyStatusLog closedDriving = DutyStatusLog.builder()
                .id(1L).shiftId(20L).dutyStatus(DutyStatus.DRIVING)
                .startedAt(now.minusSeconds(5400)).endedAt(now.minusSeconds(3600)).build(); // 30 min
        DutyStatusLog openDriving = DutyStatusLog.builder()
                .id(2L).shiftId(20L).dutyStatus(DutyStatus.DRIVING)
                .startedAt(now.minusSeconds(1200)).endedAt(null).build(); // 20 min

        when(driverShiftRepository.findByDriverIdAndClockInAtGreaterThanEqual(eq(1L), any(Instant.class)))
                .thenReturn(List.of(todayShift));
        when(dutyStatusLogRepository.findByShiftIdInAndDutyStatus(List.of(20L), DutyStatus.DRIVING))
                .thenReturn(List.of(closedDriving, openDriving));

        assertThat(driverShiftService.computeTodayDrivingMinutes(1L, now)).isEqualTo(50);
    }
}
