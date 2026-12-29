package com.smartlogistics.billing.batch;

import com.smartlogistics.billing.entity.DailyReport;
import com.smartlogistics.billing.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DailyReportBatchConfigTest {
    @Test void countsDeliveriesEvenWhenThereAreNoInvoices() throws Exception {
        var invoices = mock(InvoiceRepository.class);
        var metrics = mock(DeliveryMetricsClient.class);
        var day = LocalDate.now().minusDays(1);
        var input = new DailyReport();
        input.reportDate = day;
        when(invoices.findByPaidAtGreaterThanEqualAndPaidAtLessThan(day.atStartOfDay(), day.plusDays(1).atStartOfDay()))
                .thenReturn(List.of());
        when(metrics.day(day)).thenReturn(new DeliveryMetricsClient.Metrics(8, 4, 2, 2, 3, 1));
        DailyReport result = new DailyReportBatchConfig().dailyProcessor(invoices, metrics).process(input);
        assertEquals(8, result.totalShipments);
        assertEquals(4, result.deliveredCount);
        assertEquals(2, result.delayedCount);
        assertEquals(1, result.failedCount);
        assertEquals(new BigDecimal("66.67"), result.onTimeRatePercent);
        assertEquals(BigDecimal.ZERO, result.totalRevenue);
        assertNotNull(result.reportDate);
    }
}
