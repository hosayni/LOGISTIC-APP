package com.smartlogistics.driver.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "driver.reconcile.enabled", havingValue = "true", matchIfMissing = true)
public class AssignmentReconciliationScheduler {

    private final AssignmentService assignmentService;

    @Scheduled(
            fixedDelayString = "${driver.reconcile.delay-ms:60000}",
            initialDelayString = "${driver.reconcile.initial-delay-ms:30000}"
    )
    public void reconcile() {
        try {
            assignmentService.reconcileStaleAssignments();
        } catch (RuntimeException ex) {
            log.warn("Réconciliation automatique des missions reportée : {}", ex.getMessage());
        }
    }
}
