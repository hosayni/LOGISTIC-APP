package com.smartlogistics.client.repository;

import com.smartlogistics.client.entity.CompanyAccount;
import com.smartlogistics.client.entity.CompanyAccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyAccountRepository extends JpaRepository<CompanyAccount, Long> {

    boolean existsByTaxIdIce(String taxIdIce);

    Optional<CompanyAccount> findByTaxIdIce(String taxIdIce);

    List<CompanyAccount> findByStatus(CompanyAccountStatus status);
}
