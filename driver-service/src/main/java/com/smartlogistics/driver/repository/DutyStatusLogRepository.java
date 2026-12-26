package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.DutyStatus;
import com.smartlogistics.driver.entity.DutyStatusLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DutyStatusLogRepository extends JpaRepository<DutyStatusLog, Long> {

    List<DutyStatusLog> findByShiftIdOrderByStartedAtAsc(Long shiftId);

    List<DutyStatusLog> findByShiftIdInAndDutyStatus(List<Long> shiftIds, DutyStatus dutyStatus);
}
