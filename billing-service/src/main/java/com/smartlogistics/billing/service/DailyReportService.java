package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.DailyReport;
import com.smartlogistics.billing.repository.DailyReportRepository;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.batch.core.*;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class DailyReportService {
    private final JobLauncher launcher;
    private final Job job;
    private final DailyReportRepository reports;

    public DailyReportService(JobLauncher launcher, Job job, DailyReportRepository reports) {
        this.launcher = launcher;
        this.job = job;
        this.reports = reports;
    }

    public DailyReport trigger() {
        return generate(LocalDate.now());
    }

    // Finalize the previous calendar day, including activity after a manual preview.
    @Scheduled(cron = "0 5 0 * * *")
    public void scheduled() {
        generate(LocalDate.now().minusDays(1));
    }

    private synchronized DailyReport generate(LocalDate day) {
        var params = new JobParametersBuilder().addLocalDate("reportDate", day)
                .addString("run", UUID.randomUUID().toString()).toJobParameters();
        try {
            JobExecution execution = launcher.run(job, params);
            if (execution.getStatus() != BatchStatus.COMPLETED)
                throw new IllegalStateException("Report job failed: " + execution.getStatus());
            return reports.findByReportDateAndCurrency(day, "MAD").orElseThrow();
        } catch (Exception e) {
            throw new IllegalStateException("Could not generate report for " + day, e);
        }
    }

    public List<DailyReport> all() {
        return reports.findAll(org.springframework.data.domain.Sort.by("reportDate").descending());
    }

    public byte[] csv(Long id) throws IOException {
        DailyReport report = reports.findById(id).orElseThrow(() -> new NoSuchElementException("Report not found"));
        return Files.readAllBytes(Path.of(report.csvFilePath));
    }
}
