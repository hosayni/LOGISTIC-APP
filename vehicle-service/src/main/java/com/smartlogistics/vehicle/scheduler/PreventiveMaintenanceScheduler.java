package com.smartlogistics.vehicle.scheduler;

import com.smartlogistics.vehicle.service.PreventiveMaintenanceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreventiveMaintenanceScheduler {

    private final PreventiveMaintenanceService preventiveMaintenanceService;

    @Scheduled(cron = "${app.maintenance.preventive-cron:0 0 2 * * *}")
    @SchedulerLock(name = "preventiveMaintenanceJob", lockAtLeastFor = "PT1M", lockAtMostFor = "PT15M")
    public void runPreventiveMaintenanceCheck() {
        int created = preventiveMaintenanceService.evaluatePreventiveMaintenance(LocalDate.now());
        log.info("Preventive maintenance check completed with ShedLock: {} work order(s) generated", created);
    }
}
