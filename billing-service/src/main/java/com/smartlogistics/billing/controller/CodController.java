package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.dto.*;
import com.smartlogistics.billing.entity.*;
import com.smartlogistics.billing.service.CodLedgerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing/cod")
public class CodController {
    private final CodLedgerService ledger;
    public CodController(CodLedgerService ledger) { this.ledger=ledger; }
    @PostMapping("/internal/receipt")
    public void confirm(@Valid @RequestBody CodCollectRequest request) { ledger.confirmReceipt(request); }

    @PostMapping("/collect") public CodCustodyEntry collect(@Valid @RequestBody CodCollectRequest request) { return ledger.collect(request); }
    @PostMapping("/handover")
    public CodCustodyEntry handover(
            @Valid @RequestBody CodHandoverRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if ("DRIVER".equals(role)) {
            if (!"DEPOT_SAFE".equals(request.toAccount())
                    || request.fromAccount() == null
                    || !request.fromAccount().startsWith("DRIVER:")) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.FORBIDDEN,
                        "Un chauffeur ne peut déclarer qu'une remise vers DEPOT_SAFE");
            }
        } else if (role != null && !"ADMIN".equals(role)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Accès refusé");
        }
        return ledger.handover(request);
    }
    @PostMapping("/remittances/generate")
    public MerchantRemittanceBatch generate(@Valid @RequestBody RemittanceGenerateRequest request) { return ledger.generate(request); }
}
