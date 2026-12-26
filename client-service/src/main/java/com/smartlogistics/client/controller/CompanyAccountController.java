package com.smartlogistics.client.controller;

import com.smartlogistics.client.dto.CompanyAccountRequest;
import com.smartlogistics.client.dto.CompanyAccountResponse;
import com.smartlogistics.client.dto.CreditCheckRequest;
import com.smartlogistics.client.dto.CreditCheckResponse;
import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.service.CompanyAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/companies")
@RequiredArgsConstructor
@Tag(name = "Companies", description = "Endpoints B2B de gestion des comptes entreprises et plafonds de crédit")
public class CompanyAccountController {

    private final CompanyAccountService companyAccountService;

    @PostMapping
    @Operation(summary = "Créer un compte entreprise B2B")
    public ResponseEntity<CompanyAccountResponse> create(
            @Valid @RequestBody CompanyAccountRequest body,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        log.info("Création compte entreprise ICE={} demandée par {}", body.taxIdIce(), userEmail);
        return ResponseEntity.status(HttpStatus.CREATED).body(companyAccountService.createCompany(body));
    }

    @GetMapping
    @Operation(summary = "Lister les comptes entreprises B2B")
    public ResponseEntity<List<CompanyAccountResponse>> list(
            @RequestParam(value = "status", required = false) CompanyAccountStatus status
    ) {
        return ResponseEntity.ok(companyAccountService.getAllCompanies(status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un compte entreprise B2B par identifiant")
    public ResponseEntity<CompanyAccountResponse> fetchById(@PathVariable Long id) {
        return ResponseEntity.ok(companyAccountService.getCompanyById(id));
    }

    @PostMapping("/{id}/credit-check")
    @Operation(summary = "Vérifier le plafond de crédit d'une entreprise avant expédition")
    public ResponseEntity<CreditCheckResponse> checkCredit(
            @PathVariable Long id,
            @Valid @RequestBody CreditCheckRequest body
    ) {
        return ResponseEntity.ok(companyAccountService.checkCredit(id, body));
    }
}
