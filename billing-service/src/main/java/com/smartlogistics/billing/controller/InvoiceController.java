package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.CreateInvoiceRequest;
import com.smartlogistics.billing.entity.Invoice;
import com.smartlogistics.billing.repository.InvoiceRepository;
import com.smartlogistics.billing.service.InvoiceIssuanceService;
import com.smartlogistics.billing.service.BankTransferService;
import com.smartlogistics.billing.entity.BankTransferProof;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {
    private final InvoiceRepository repo;
    private final InvoiceIssuanceService issuance;
    private final BankTransferService bankTransfers;
    public InvoiceController(InvoiceRepository repo, InvoiceIssuanceService issuance, BankTransferService bankTransfers) {
        this.repo=repo; this.issuance=issuance; this.bankTransfers=bankTransfers;
    }

    @PostMapping
    public Invoice create(@Valid @RequestBody CreateInvoiceRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (role != null) requireAdmin(role);
        Invoice invoice=new Invoice(); invoice.invoiceNumber=request.invoiceNumber(); invoice.shipmentId=request.shipmentId();
        invoice.clientId=request.clientId(); invoice.clientIce=request.clientIce(); invoice.clientEmail=request.clientEmail(); invoice.amount=request.amount(); invoice.currency=request.currency();
        invoice.status=Invoice.Status.PENDING; invoice.issuedAt=LocalDateTime.now(); return repo.save(invoice);
    }
    @GetMapping
    public List<Invoice> all(
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("CLIENT".equals(role)) {
            if (accountClientId == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            return repo.findByClientIdOrderByIssuedAtDesc(accountClientId);
        }
        return repo.findAll();
    }

    @GetMapping("/client/{clientId}")
    public List<Invoice> client(
            @PathVariable Long clientId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("CLIENT".equals(role) && (accountClientId == null || !accountClientId.equals(clientId))) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return repo.findByClientIdOrderByIssuedAtDesc(clientId);
    }
    @PatchMapping("/{id}/pay") public Invoice pay(@PathVariable Long id, @RequestHeader("X-User-Role") String role) {
        requireAdmin(role); return bankTransfers.confirmPayment(id);
    }
    @PostMapping("/{id}/issue")
    public Invoice issue(@PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (role != null) requireAdmin(role);
        return issuance.issue(id);
    }
    @PostMapping("/{id}/credit-note")
    public Invoice creditNote(@PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (role != null) requireAdmin(role);
        return issuance.createCreditNote(id);
    }
    @GetMapping(value="/{id}/pdf", produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-Client-Id", required = false) Long accountClientId
    ) {
        if ("CLIENT".equals(role)) {
            Invoice invoice = repo.findById(id).orElseThrow(() -> new NoSuchElementException("Invoice not found"));
            if (accountClientId == null || !accountClientId.equals(invoice.clientId)) {
                throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            }
        }
        InvoiceIssuanceService.DownloadedInvoicePdf doc = issuance.downloadWithReference(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=invoice-" + id + ".pdf")
                .header("X-Document-Reference", doc.pdfReference())
                .body(doc.content());
    }

    @PostMapping(value="/{id}/bank-transfer-proof", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public BankTransferProof uploadProof(@PathVariable Long id, @RequestPart("file") MultipartFile file,
            @RequestHeader(value="X-User-Role", required=false) String role,
            @RequestHeader(value="X-Client-Id", required=false) Long accountClientId) throws IOException {
        if ("CLIENT".equals(role) && (accountClientId == null || repo.findById(id).filter(i -> accountClientId.equals(i.clientId)).isEmpty()))
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
        if (file.isEmpty()) throw new IllegalArgumentException("Bank transfer proof file is empty");
        if (file.getSize() > 10L * 1024 * 1024) throw new IllegalArgumentException("Bank transfer proof exceeds 10 MB");
        return bankTransfers.uploadProof(id, file.getContentType(), file.getBytes());
    }

    @PostMapping("/{id}/confirm-payment")
    public Invoice confirmPayment(@PathVariable Long id, @RequestHeader("X-User-Role") String role) {
        requireAdmin(role); return bankTransfers.confirmPayment(id);
    }

    private static void requireAdmin(String role) {
        if (!"ADMIN".equals(role)) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "ADMIN role required");
    }
}
