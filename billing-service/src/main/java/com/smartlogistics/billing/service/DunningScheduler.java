package com.smartlogistics.billing.service;

import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.InvoiceRepository;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class DunningScheduler {
    private static final Logger log=LoggerFactory.getLogger(DunningScheduler.class);
    private final InvoiceRepository invoices;
    private final JavaMailSender mailSender;
    public DunningScheduler(InvoiceRepository invoices, JavaMailSender mailSender) { this.invoices=invoices; this.mailSender=mailSender; }

    @Scheduled(cron="${billing.dunning.cron:0 0 9 * * *}")
    public void sendOverdueReminders() {
        for (Invoice invoice : overdueInvoices()) {
            if (invoice.clientEmail == null || invoice.clientEmail.isBlank()) continue;
            try {
                long days=daysOverdue(invoice, LocalDate.now());
                SimpleMailMessage mail=new SimpleMailMessage(); mail.setTo(invoice.clientEmail);
                mail.setSubject("Rappel de paiement — facture " + invoice.invoiceNumber);
                mail.setText("Bonjour, la facture " + invoice.invoiceNumber + " d’un montant de " + invoice.totalTtc
                        + " " + invoice.currency + " est échue depuis " + days + " jour(s). Merci de procéder au règlement par virement bancaire.");
                mailSender.send(mail);
            } catch (RuntimeException e) { log.warn("Could not send dunning email for invoice {}", invoice.id, e); }
        }
    }

    public Map<String, List<OverdueInvoice>> overdueByAging() {
        Map<String, List<OverdueInvoice>> buckets=new LinkedHashMap<>();
        buckets.put("0-30", new ArrayList<>()); buckets.put("31-60", new ArrayList<>());
        buckets.put("61-90", new ArrayList<>()); buckets.put("90+", new ArrayList<>());
        LocalDate today=LocalDate.now();
        for (Invoice invoice : overdueInvoices()) {
            long days=daysOverdue(invoice, today);
            String bucket=days <= 30 ? "0-30" : days <= 60 ? "31-60" : days <= 90 ? "61-90" : "90+";
            buckets.get(bucket).add(new OverdueInvoice(invoice.id, invoice.invoiceNumber, invoice.clientId,
                    invoice.amount, invoice.currency, invoice.dueDate, days));
        }
        return buckets;
    }

    private List<Invoice> overdueInvoices() {
        return invoices.findByDueDateLessThanEqualAndIsDisputedFalseAndStatusIn(LocalDate.now(),
                List.of(Invoice.Status.ISSUED, Invoice.Status.OVERDUE)).stream()
                .filter(invoice -> invoice.documentType == Invoice.DocumentType.INVOICE)
                .toList();
    }
    private static long daysOverdue(Invoice invoice, LocalDate today) { return Math.max(0, ChronoUnit.DAYS.between(invoice.dueDate, today)); }
    public record OverdueInvoice(Long id, String invoiceNumber, Long clientId, java.math.BigDecimal amount,
            String currency, LocalDate dueDate, long daysOverdue) {}
}
