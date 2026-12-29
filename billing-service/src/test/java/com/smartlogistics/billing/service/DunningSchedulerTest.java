package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.InvoiceRepository;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DunningSchedulerTest {
    @Test void putsOverdueInvoicesIntoNonOverlappingAgingBands() {
        InvoiceRepository invoices=mock(InvoiceRepository.class);
        List<Invoice> rows=List.of(invoice(1, 30), invoice(2, 31), invoice(3, 61), invoice(4, 90), invoice(5, 91));
        when(invoices.findByDueDateLessThanEqualAndIsDisputedFalseAndStatusIn(any(), anyCollection())).thenReturn(rows);
        var result=new DunningScheduler(invoices, mock(JavaMailSender.class)).overdueByAging();
        assertEquals(List.of(1L), result.get("0-30").stream().map(DunningScheduler.OverdueInvoice::id).toList());
        assertEquals(List.of(2L), result.get("31-60").stream().map(DunningScheduler.OverdueInvoice::id).toList());
        assertEquals(List.of(3L, 4L), result.get("61-90").stream().map(DunningScheduler.OverdueInvoice::id).toList());
        assertEquals(List.of(5L), result.get("90+").stream().map(DunningScheduler.OverdueInvoice::id).toList());
    }
    private static Invoice invoice(long id, long days) {
        Invoice invoice=new Invoice(); invoice.id=id; invoice.invoiceNumber="FAC-" + id; invoice.dueDate=LocalDate.now().minusDays(days);
        invoice.amount=java.math.BigDecimal.TEN; invoice.currency="MAD"; invoice.status=Invoice.Status.ISSUED; return invoice;
    }
}
