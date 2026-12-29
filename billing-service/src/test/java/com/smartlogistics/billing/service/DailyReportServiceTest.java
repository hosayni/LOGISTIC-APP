package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.DailyReport;
import com.smartlogistics.billing.repository.DailyReportRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.*;
import org.springframework.batch.core.launch.JobLauncher;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DailyReportServiceTest {
    @Test void scheduledRunRefreshesThePreviousDayAfterAPreview() throws Exception {
        JobLauncher launcher=mock(JobLauncher.class); Job job=mock(Job.class); DailyReportRepository reports=mock(DailyReportRepository.class);
        var day = LocalDate.now().minusDays(1);
        DailyReport report = new DailyReport();
        report.reportDate = day;
        when(reports.findByReportDateAndCurrency(day, "MAD")).thenReturn(Optional.of(report));
        JobExecution execution = mock(JobExecution.class);
        when(execution.getStatus()).thenReturn(BatchStatus.COMPLETED);
        when(launcher.run(eq(job), any())).thenReturn(execution);
        new DailyReportService(launcher, job, reports).scheduled();
        verify(launcher).run(eq(job), argThat(p -> day.equals(p.getLocalDate("reportDate"))));
        verify(reports).findByReportDateAndCurrency(day, "MAD");
    }
}
