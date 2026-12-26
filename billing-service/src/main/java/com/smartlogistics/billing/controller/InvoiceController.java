package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.CreateInvoiceRequest;
import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.InvoiceRepository;
import com.smartlogistics.billing.service.InvoiceIssuanceService;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {
    private final InvoiceRepository repo;
    private final InvoiceIssuanceService issuance;
    public InvoiceController(InvoiceRepository repo, InvoiceIssuanceService issuance) { this.repo=repo; this.issuance=issuance; }

    @PostMapping
    public Invoice create(@Valid @RequestBody CreateInvoiceRequest request) {
        Invoice invoice=new Invoice(); invoice.invoiceNumber=request.invoiceNumber(); invoice.shipmentId=request.shipmentId();
        invoice.clientId=request.clientId(); invoice.clientIce=request.clientIce(); invoice.amount=request.amount(); invoice.currency=request.currency();
        invoice.status=Invoice.Status.PENDING; invoice.issuedAt=LocalDateTime.now(); return repo.save(invoice);
    }
    @GetMapping public List<Invoice> all() { return repo.findAll(); }
    @GetMapping("/client/{clientId}") public List<Invoice> client(@PathVariable Long clientId) { return repo.findByClientIdOrderByIssuedAtDesc(clientId); }
    @PatchMapping("/{id}/pay") public Invoice pay(@PathVariable Long id) {
        Invoice invoice=repo.findById(id).orElseThrow(() -> new NoSuchElementException("Invoice not found"));
        invoice.status=Invoice.Status.PAID; invoice.paidAt=LocalDateTime.now(); return repo.save(invoice);
    }
    @PostMapping("/{id}/issue") public Invoice issue(@PathVariable Long id) { return issuance.issue(id); }
    @PostMapping("/{id}/credit-note") public Invoice creditNote(@PathVariable Long id) { return issuance.createCreditNote(id); }
    @GetMapping(value="/{id}/pdf", produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        byte[] body=issuance.download(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=invoice-" + id + ".pdf").body(body);
    }
}
