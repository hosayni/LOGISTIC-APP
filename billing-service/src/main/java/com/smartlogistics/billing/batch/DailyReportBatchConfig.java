package com.smartlogistics.billing.batch;
import com.smartlogistics.billing.entity.*;import com.smartlogistics.billing.repository.*;import java.math.*;import java.nio.file.*;import java.time.*;import java.util.*;import org.springframework.batch.core.*;import org.springframework.batch.core.repository.JobRepository;import org.springframework.batch.core.configuration.annotation.*;import org.springframework.batch.core.job.builder.JobBuilder;import org.springframework.batch.core.step.builder.StepBuilder;import org.springframework.batch.item.*;import org.springframework.batch.item.support.ListItemReader;import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.*;import org.springframework.transaction.PlatformTransactionManager;
@Configuration
public class DailyReportBatchConfig {

    @Bean
    Job dailyLogisticsReportJob(JobRepository jr, Step dailyReportStep) {
        return new JobBuilder("dailyLogisticsReportJob", jr).start(dailyReportStep).build();
    }

    @Bean
    Step dailyReportStep(
            JobRepository jr,
            PlatformTransactionManager tm,
            ItemReader<DailyReport> dailyReader,
            ItemProcessor<DailyReport, DailyReport> dailyProcessor,
            ItemWriter<DailyReport> dailyWriter
    ) {
        return new StepBuilder("dailyReportStep", jr)
                .<DailyReport, DailyReport>chunk(1, tm)
                .reader(dailyReader)
                .processor(dailyProcessor)
                .writer(dailyWriter)
                .build();
    }

    @Bean
    @StepScope
    ItemReader<DailyReport> dailyReader(@Value("#{jobParameters['reportDate']}") LocalDate reportDate) {
        var report = new DailyReport();
        report.reportDate = reportDate;
        return new ListItemReader<>(List.of(report));
    }

    @Bean
    ItemProcessor<DailyReport, DailyReport> dailyProcessor(InvoiceRepository invoices, DeliveryMetricsClient metrics) {
        return r -> {
            LocalDate d = Objects.requireNonNull(r.reportDate);
            var todayInvoices = invoices.findByPaidAtGreaterThanEqualAndPaidAtLessThan(
                    d.atStartOfDay(), d.plusDays(1).atStartOfDay());
            var activity = metrics.day(d);
            r.reportDate = d;
            r.currency = "MAD";
            r.totalShipments = activity.total();
            r.deliveredCount = activity.delivered();
            r.delayedCount = activity.delayed();
            r.failedCount = activity.failed();
            r.datedDeliveries = activity.datedDeliveries();
            r.onTimeRatePercent = activity.datedDeliveries() == 0 ? null
                    : BigDecimal.valueOf(activity.onTime() * 100L)
                        .divide(BigDecimal.valueOf(activity.datedDeliveries()), 2, RoundingMode.HALF_UP);
            r.totalRevenue = todayInvoices.stream()
                    .filter(i -> i.status == Invoice.Status.PAID && i.documentType == Invoice.DocumentType.INVOICE
                            && "MAD".equals(i.currency))
                    .map(i -> i.totalTtc != null ? i.totalTtc : i.amount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            r.generatedAt = LocalDateTime.now();
            return r;
        };
    }

    @Bean
    ItemWriter<DailyReport> dailyWriter(
            DailyReportRepository reports,
            @Value("${app.reports.output-dir:./reports-output}") String dir
    ) {
        return chunk -> {
            for (DailyReport r : chunk) {
                try {
                    Path folder = Path.of(dir);
                    Files.createDirectories(folder);
                    Path path = folder.resolve("daily-report-" + r.reportDate + "-" + r.currency + ".csv");
                    Files.writeString(path,
                            "date,currency,totalShipments,deliveredCount,delayedCount,failedCount,datedDeliveries,onTimeRatePercent,totalRevenue\n"
                                    + r.reportDate + "," + r.currency + "," + r.totalShipments + ","
                                    + r.deliveredCount + "," + r.delayedCount + "," + r.failedCount + "," + r.datedDeliveries + ","
                                    + Objects.toString(r.onTimeRatePercent, "") + ","
                                    + r.totalRevenue + "\n");
                    r.csvFilePath = path.toAbsolutePath().toString();
                    DailyReport old = reports.findByReportDateAndCurrency(r.reportDate, r.currency).orElse(null);
                    if (old != null) r.id = old.id;
                    reports.save(r);
                } catch (Exception e) {
                    throw new IllegalStateException("Could not write daily report", e);
                }
            }
        };
    }
}

