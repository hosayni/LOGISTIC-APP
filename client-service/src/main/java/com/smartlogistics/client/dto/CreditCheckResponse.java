package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.entity.CreditCheckMode;

import java.math.BigDecimal;

public record CreditCheckResponse(
        Long companyId,
        boolean approved,
        String decision,
        CreditCheckMode creditCheckMode,
        CompanyAccountStatus status,
        BigDecimal requestedAmount,
        BigDecimal currentExposure,
        BigDecimal projectedExposure,
        BigDecimal creditLimit,
        BigDecimal remainingCredit,
        String message
) {
}
