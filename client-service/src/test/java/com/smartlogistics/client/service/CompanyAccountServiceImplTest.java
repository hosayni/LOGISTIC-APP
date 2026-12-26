package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.CompanyAccountRequest;
import com.smartlogistics.client.dto.CompanyAccountResponse;
import com.smartlogistics.client.dto.CreditCheckRequest;
import com.smartlogistics.client.dto.CreditCheckResponse;
import com.smartlogistics.client.entity.Address;
import com.smartlogistics.client.entity.CompanyAccount;
import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.entity.CreditCheckMode;
import com.smartlogistics.client.exception.BusinessRuleException;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.exception.ResourceNotFoundException;
import com.smartlogistics.client.repository.CompanyAccountRepository;
import jakarta.persistence.Version;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.hibernate.envers.RelationTargetAuditMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyAccountServiceImplTest {

    @Mock
    private CompanyAccountRepository companyAccountRepository;

    @InjectMocks
    private CompanyAccountServiceImpl companyAccountService;

    @Test
    void createCompanyShouldApplyDefaultsAndPersist() {
        CompanyAccountRequest request = new CompanyAccountRequest(
                " Atlas Logistics SARL ",
                "001234567000089",
                "MA12345678",
                new BigDecimal("50000.00"),
                null,
                null,
                null
        );
        when(companyAccountRepository.existsByTaxIdIce("001234567000089")).thenReturn(false);
        when(companyAccountRepository.save(any(CompanyAccount.class))).thenAnswer(inv -> {
            CompanyAccount entity = inv.getArgument(0);
            entity.setId(1L);
            entity.setVersion(0L);
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            return entity;
        });

        CompanyAccountResponse response = companyAccountService.createCompany(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.legalName()).isEqualTo("Atlas Logistics SARL");
        assertThat(response.taxIdIce()).isEqualTo("001234567000089");
        assertThat(response.currentExposure()).isEqualByComparingTo("0.00");
        assertThat(response.availableCredit()).isEqualByComparingTo("50000.00");
        assertThat(response.creditCheckMode()).isEqualTo(CreditCheckMode.WARN);
        assertThat(response.status()).isEqualTo(CompanyAccountStatus.ACTIVE);
        verify(companyAccountRepository).save(any(CompanyAccount.class));
    }

    @Test
    void createCompanyShouldRejectInvalidIce() {
        CompanyAccountRequest request = new CompanyAccountRequest(
                "Bad ICE Corp",
                "12345",
                null,
                new BigDecimal("1000.00"),
                null,
                CreditCheckMode.BLOCK,
                CompanyAccountStatus.ACTIVE
        );

        assertThatThrownBy(() -> companyAccountService.createCompany(request))
                .isInstanceOf(BusinessRuleException.class);
        verify(companyAccountRepository, never()).save(any());
    }

    @Test
    void createCompanyShouldRejectDuplicateIce() {
        CompanyAccountRequest request = new CompanyAccountRequest(
                "Dup Corp",
                "001234567000089",
                null,
                new BigDecimal("1000.00"),
                null,
                CreditCheckMode.WARN,
                CompanyAccountStatus.ACTIVE
        );
        when(companyAccountRepository.existsByTaxIdIce("001234567000089")).thenReturn(true);

        assertThatThrownBy(() -> companyAccountService.createCompany(request))
                .isInstanceOf(DuplicateResourceException.class);
        verify(companyAccountRepository, never()).save(any());
    }

    @Test
    void getAllCompaniesShouldFilterByStatusWhenProvided() {
        CompanyAccount active = sampleCompany(1L, CompanyAccountStatus.ACTIVE, CreditCheckMode.WARN, "10000.00", "2000.00");
        when(companyAccountRepository.findByStatus(CompanyAccountStatus.ACTIVE)).thenReturn(List.of(active));

        List<CompanyAccountResponse> result = companyAccountService.getAllCompanies(CompanyAccountStatus.ACTIVE);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).availableCredit()).isEqualByComparingTo("8000.00");
    }

    @Test
    void getCompanyByIdShouldThrowWhenNotFound() {
        when(companyAccountRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> companyAccountService.getCompanyById(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void checkCreditShouldApproveWhenWithinLimit() {
        CompanyAccount company = sampleCompany(1L, CompanyAccountStatus.ACTIVE, CreditCheckMode.BLOCK, "10000.00", "2500.00");
        when(companyAccountRepository.findById(1L)).thenReturn(Optional.of(company));

        CreditCheckResponse response = companyAccountService.checkCredit(1L, new CreditCheckRequest(new BigDecimal("7500.00"), "SHP-001"));

        assertThat(response.approved()).isTrue();
        assertThat(response.decision()).isEqualTo("APPROVED");
        assertThat(response.projectedExposure()).isEqualByComparingTo("10000.00");
        assertThat(response.remainingCredit()).isEqualByComparingTo("0.00");
    }

    @Test
    void checkCreditShouldApproveWithWarningWhenExceededInWarnMode() {
        CompanyAccount company = sampleCompany(1L, CompanyAccountStatus.ACTIVE, CreditCheckMode.WARN, "10000.00", "8000.00");
        when(companyAccountRepository.findById(1L)).thenReturn(Optional.of(company));

        CreditCheckResponse response = companyAccountService.checkCredit(1L, new CreditCheckRequest(new BigDecimal("3500.00"), "SHP-002"));

        assertThat(response.approved()).isTrue();
        assertThat(response.decision()).isEqualTo("APPROVED_WITH_WARNING");
        assertThat(response.remainingCredit()).isEqualByComparingTo("-1500.00");
    }

    @Test
    void checkCreditShouldBlockWhenExceededInBlockMode() {
        CompanyAccount company = sampleCompany(1L, CompanyAccountStatus.ACTIVE, CreditCheckMode.BLOCK, "10000.00", "9000.00");
        when(companyAccountRepository.findById(1L)).thenReturn(Optional.of(company));

        CreditCheckResponse response = companyAccountService.checkCredit(1L, new CreditCheckRequest(new BigDecimal("2000.00"), "SHP-003"));

        assertThat(response.approved()).isFalse();
        assertThat(response.decision()).isEqualTo("BLOCKED");
    }

    @Test
    void checkCreditShouldBlockWhenAccountSuspendedEvenWithinLimit() {
        CompanyAccount company = sampleCompany(1L, CompanyAccountStatus.SUSPENDED, CreditCheckMode.WARN, "50000.00", "0.00");
        when(companyAccountRepository.findById(1L)).thenReturn(Optional.of(company));

        CreditCheckResponse response = companyAccountService.checkCredit(1L, new CreditCheckRequest(new BigDecimal("100.00"), "SHP-004"));

        assertThat(response.approved()).isFalse();
        assertThat(response.decision()).isEqualTo("BLOCKED");
    }

    @Test
    void checkCreditShouldRejectNonPositiveAmount() {
        assertThatThrownBy(() -> companyAccountService.checkCredit(1L, new CreditCheckRequest(BigDecimal.ZERO, "SHP-005")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void entitiesShouldCarryExpectedEnversAndOptimisticLockingAnnotations() throws NoSuchFieldException {
        assertThat(CompanyAccount.class.isAnnotationPresent(Audited.class)).isTrue();
        Field versionField = CompanyAccount.class.getDeclaredField("version");
        assertThat(versionField.isAnnotationPresent(Version.class)).isTrue();
        Field vatField = CompanyAccount.class.getDeclaredField("vatNumber");
        assertThat(vatField.isAnnotationPresent(NotAudited.class)).isTrue();

        assertThat(Address.class.isAnnotationPresent(Audited.class)).isTrue();
        Field instructionsField = Address.class.getDeclaredField("deliveryInstructions");
        assertThat(instructionsField.isAnnotationPresent(NotAudited.class)).isTrue();
        Field clientField = Address.class.getDeclaredField("client");
        Audited clientAudit = clientField.getAnnotation(Audited.class);
        assertThat(clientAudit).isNotNull();
        assertThat(clientAudit.targetAuditMode()).isEqualTo(RelationTargetAuditMode.NOT_AUDITED);
    }

    private CompanyAccount sampleCompany(
            Long id,
            CompanyAccountStatus status,
            CreditCheckMode mode,
            String creditLimit,
            String currentExposure
    ) {
        return CompanyAccount.builder()
                .id(id)
                .legalName("Atlas B2B SARL")
                .taxIdIce("001234567000089")
                .vatNumber("MA12345678")
                .creditLimit(new BigDecimal(creditLimit))
                .currentExposure(new BigDecimal(currentExposure))
                .creditCheckMode(mode)
                .status(status)
                .version(0L)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
