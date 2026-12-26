package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.entity.CreditCheckMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CompanyAccountResponse(
        Long id,
        String legalName,
        String taxIdIce,
        String vatNumber,
        BigDecimal creditLimit,
        BigDecimal currentExposure,
        BigDecimal availableCredit,
        CreditCheckMode creditCheckMode,
        CompanyAccountStatus status,
        Long version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
