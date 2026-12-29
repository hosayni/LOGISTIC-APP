package com.smartlogistics.vehicle.scheduler;

import com.smartlogistics.vehicle.service.VehicleDocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@RequiredArgsConstructor
@Slf4j
public class VehicleComplianceScheduler {

    private final VehicleDocumentService vehicleDocumentService;

    @Scheduled(cron = "${app.compliance.cron:0 0 6 * * *}")
    @SchedulerLock(name = "vehicleComplianceDailyCheck", lockAtMostFor = "PT15M", lockAtLeastFor = "PT1M")
    public void checkExpiringDocumentsDaily() {
        int alerts = vehicleDocumentService.evaluateDocumentExpirations(LocalDate.now());
        log.info("Daily vehicle compliance check completed: {} new alert(s) created", alerts);
    }
}
