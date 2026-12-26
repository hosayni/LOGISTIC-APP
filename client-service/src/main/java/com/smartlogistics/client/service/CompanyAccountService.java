package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.CompanyAccountRequest;
import com.smartlogistics.client.dto.CompanyAccountResponse;
import com.smartlogistics.client.dto.CreditCheckRequest;
import com.smartlogistics.client.dto.CreditCheckResponse;
import com.smartlogistics.client.entity.CompanyAccountStatus;

import java.util.List;

public interface CompanyAccountService {

    CompanyAccountResponse createCompany(CompanyAccountRequest request);

    List<CompanyAccountResponse> getAllCompanies(CompanyAccountStatus status);

    CompanyAccountResponse getCompanyById(Long id);

    CreditCheckResponse checkCredit(Long id, CreditCheckRequest request);
}
