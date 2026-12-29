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
    @PostMapping("/handover") public CodCustodyEntry handover(@Valid @RequestBody CodHandoverRequest request) { return ledger.handover(request); }
    @PostMapping("/remittances/generate")
    public MerchantRemittanceBatch generate(@Valid @RequestBody RemittanceGenerateRequest request) { return ledger.generate(request); }
}
