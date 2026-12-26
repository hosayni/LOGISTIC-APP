package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.CompanyAccountRequest;
import com.smartlogistics.client.dto.CompanyAccountResponse;
import com.smartlogistics.client.dto.CreditCheckRequest;
import com.smartlogistics.client.dto.CreditCheckResponse;
import com.smartlogistics.client.entity.CompanyAccount;
import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.entity.CreditCheckMode;
import com.smartlogistics.client.exception.BusinessRuleException;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.exception.ResourceNotFoundException;
import com.smartlogistics.client.repository.CompanyAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional
public class CompanyAccountServiceImpl implements CompanyAccountService {

    private static final Pattern ICE_PATTERN = Pattern.compile("^\\d{15}$");

    private final CompanyAccountRepository companyAccountRepository;

    @Override
    public CompanyAccountResponse createCompany(CompanyAccountRequest request) {
        String normalizedIce = request.taxIdIce() == null ? "" : request.taxIdIce().trim();
        if (!ICE_PATTERN.matcher(normalizedIce).matches()) {
            throw new BusinessRuleException("L'ICE doit contenir exactement 15 chiffres");
        }
        if (companyAccountRepository.existsByTaxIdIce(normalizedIce)) {
            throw new DuplicateResourceException("Un compte entreprise existe déjà avec l'ICE : " + normalizedIce);
        }

        BigDecimal creditLimit = request.creditLimit() != null ? request.creditLimit() : BigDecimal.ZERO;
        BigDecimal currentExposure = request.currentExposure() != null ? request.currentExposure() : BigDecimal.ZERO;
        if (creditLimit.compareTo(BigDecimal.ZERO) < 0 || currentExposure.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("Le plafond de crédit et l'encours doivent être positifs ou nuls");
        }

        String vatNumber = request.vatNumber() == null || request.vatNumber().isBlank()
                ? null
                : request.vatNumber().trim();

        CompanyAccount entity = CompanyAccount.builder()
                .legalName(request.legalName().trim())
                .taxIdIce(normalizedIce)
                .vatNumber(vatNumber)
                .creditLimit(creditLimit)
                .currentExposure(currentExposure)
                .creditCheckMode(request.creditCheckMode() != null ? request.creditCheckMode() : CreditCheckMode.WARN)
                .status(request.status() != null ? request.status() : CompanyAccountStatus.ACTIVE)
                .build();

        CompanyAccount saved = companyAccountRepository.save(entity);
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyAccountResponse> getAllCompanies(CompanyAccountStatus status) {
        List<CompanyAccount> list = status != null
                ? companyAccountRepository.findByStatus(status)
                : companyAccountRepository.findAll();
        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyAccountResponse getCompanyById(Long id) {
        return toResponse(findByIdOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public CreditCheckResponse checkCredit(Long id, CreditCheckRequest request) {
        if (request == null || request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Le montant demandé doit être strictement positif");
        }

        CompanyAccount company = findByIdOrThrow(id);
        BigDecimal currentExposure = company.getCurrentExposure() != null ? company.getCurrentExposure() : BigDecimal.ZERO;
        BigDecimal creditLimit = company.getCreditLimit() != null ? company.getCreditLimit() : BigDecimal.ZERO;
        BigDecimal projectedExposure = currentExposure.add(request.amount());
        BigDecimal remainingCredit = creditLimit.subtract(projectedExposure);

        if (company.getStatus() != CompanyAccountStatus.ACTIVE) {
            return new CreditCheckResponse(
                    company.getId(),
                    false,
                    "BLOCKED",
                    company.getCreditCheckMode(),
                    company.getStatus(),
                    request.amount(),
                    currentExposure,
                    projectedExposure,
                    creditLimit,
                    remainingCredit,
                    "Compte entreprise non actif (" + company.getStatus() + ") : expédition bloquée"
            );
        }

        if (projectedExposure.compareTo(creditLimit) <= 0) {
            return new CreditCheckResponse(
                    company.getId(),
                    true,
                    "APPROVED",
                    company.getCreditCheckMode(),
                    company.getStatus(),
                    request.amount(),
                    currentExposure,
                    projectedExposure,
                    creditLimit,
                    remainingCredit,
                    "Plafond de crédit respecté"
            );
        }

        if (company.getCreditCheckMode() == CreditCheckMode.WARN) {
            return new CreditCheckResponse(
                    company.getId(),
                    true,
                    "APPROVED_WITH_WARNING",
                    company.getCreditCheckMode(),
                    company.getStatus(),
                    request.amount(),
                    currentExposure,
                    projectedExposure,
                    creditLimit,
                    remainingCredit,
                    "Alerte : dépassement du plafond de crédit autorisé en mode WARN"
            );
        }

        return new CreditCheckResponse(
                company.getId(),
                false,
                "BLOCKED",
                company.getCreditCheckMode(),
                company.getStatus(),
                request.amount(),
                currentExposure,
                projectedExposure,
                creditLimit,
                remainingCredit,
                "Plafond de crédit dépassé (mode BLOCK) : expédition refusée"
        );
    }

    private CompanyAccount findByIdOrThrow(Long id) {
        return companyAccountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compte entreprise introuvable avec l'identifiant : " + id));
    }

    private CompanyAccountResponse toResponse(CompanyAccount entity) {
        BigDecimal limit = entity.getCreditLimit() != null ? entity.getCreditLimit() : BigDecimal.ZERO;
        BigDecimal exposure = entity.getCurrentExposure() != null ? entity.getCurrentExposure() : BigDecimal.ZERO;
        return new CompanyAccountResponse(
                entity.getId(),
                entity.getLegalName(),
                entity.getTaxIdIce(),
                entity.getVatNumber(),
                limit,
                exposure,
                limit.subtract(exposure),
                entity.getCreditCheckMode(),
                entity.getStatus(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
