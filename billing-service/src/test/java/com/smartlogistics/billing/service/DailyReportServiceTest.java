package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.DailyReport;
import com.smartlogistics.billing.repository.DailyReportRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.launch.JobLauncher;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DailyReportServiceTest {
    @Test void repeatedTriggerReturnsTodaysMadReportWithoutLaunchingAnotherJob() {
        JobLauncher launcher=mock(JobLauncher.class); Job job=mock(Job.class); DailyReportRepository reports=mock(DailyReportRepository.class);
        DailyReport report=new DailyReport(); report.reportDate=LocalDate.now();
        when(reports.findByReportDateAndCurrency(LocalDate.now(), "MAD")).thenReturn(Optional.of(report));
        assertSame(report, new DailyReportService(launcher, job, reports).trigger());
        verifyNoInteractions(launcher);
    }
}
