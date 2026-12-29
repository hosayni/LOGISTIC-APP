package com.smartlogistics.billing.controller;

import com.smartlogistics.billing.client.DriverIdentityClient;
import com.smartlogistics.billing.dto.*;
import com.smartlogistics.billing.entity.*;
import com.smartlogistics.billing.service.CodLedgerService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/billing/cod")
public class CodController {
    private final CodLedgerService ledger;
    private final DriverIdentityClient driverIdentityClient;

    public CodController(CodLedgerService ledger) {
        this(ledger, null);
    }

    @Autowired
    public CodController(CodLedgerService ledger, @Autowired(required = false) DriverIdentityClient driverIdentityClient) {
        this.ledger = ledger;
        this.driverIdentityClient = driverIdentityClient;
    }

    @PostMapping("/internal/receipt")
    public void confirm(@Valid @RequestBody CodCollectRequest request) {
        ledger.confirmReceipt(request);
    }

    @PostMapping("/collect")
    public CodCustodyEntry collect(@Valid @RequestBody CodCollectRequest request) {
        return ledger.collect(request);
    }

    @PostMapping("/handover")
    public CodCustodyEntry handover(
            @Valid @RequestBody CodHandoverRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        if ("DRIVER".equals(role)) {
            if (userId == null || driverIdentityClient == null) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Impossible de vérifier l'identité du chauffeur");
            }
            Long ownDriverId = driverIdentityClient.findDriverIdByUserId(userId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Profil chauffeur introuvable pour ce compte"));
            String expectedFrom = "DRIVER:" + ownDriverId;
            if (!"DEPOT_SAFE".equals(request.toAccount()) || !expectedFrom.equals(request.fromAccount())) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Un chauffeur ne peut déclarer une remise que depuis son propre compte (" + expectedFrom + ") vers DEPOT_SAFE");
            }
        } else if (role != null && !"ADMIN".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
        }
        return ledger.handover(request);
    }

    @PostMapping("/remittances/generate")
    public MerchantRemittanceBatch generate(@Valid @RequestBody RemittanceGenerateRequest request) {
        return ledger.generate(request);
    }
}
