package com.smartlogistics.client.config;

import com.smartlogistics.client.entity.Address;
import com.smartlogistics.client.entity.AddressType;
import com.smartlogistics.client.entity.AddressValidationStatus;
import com.smartlogistics.client.entity.Client;
import com.smartlogistics.client.entity.CompanyAccount;
import com.smartlogistics.client.entity.CompanyAccountStatus;
import com.smartlogistics.client.entity.CreditCheckMode;
import com.smartlogistics.client.entity.NotificationPreference;
import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import com.smartlogistics.client.repository.ClientRepository;
import com.smartlogistics.client.repository.CompanyAccountRepository;
import com.smartlogistics.client.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Slf4j
@Component
@Profile("!prod")
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final String DEMO_COMPANY_ICE = "001234567000089";
    private static final String DEMO_CLIENT_EMAIL = "client@smartlogistics.com";

    private final UserAccountRepository userAccountRepository;
    private final ClientRepository clientRepository;
    private final CompanyAccountRepository companyAccountRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        // Ordre fixe pour des IDs cohérents sur base neuve (ADMIN=1, CLIENT=2, DRIVER=3)
        seedUserIfAbsent("Administrateur SmartLogistics", "admin@smartlogistics.com", "admin123", Role.ADMIN);
        UserAccount clientUser = seedUserIfAbsent("Client Démo", DEMO_CLIENT_EMAIL, "client123", Role.CLIENT);
        seedUserIfAbsent("Chauffeur Démo", "driver@smartlogistics.com", "driver123", Role.DRIVER);

        CompanyAccount demoCompany = seedDemoCompanyIfAbsent();
        seedDemoClientIfAbsent(clientUser, demoCompany);
    }

    private UserAccount seedUserIfAbsent(String fullName, String email, String rawPassword, Role role) {
        String normalized = email.trim().toLowerCase();
        return userAccountRepository.findByEmailIgnoreCase(normalized).orElseGet(() -> {
            UserAccount user = UserAccount.builder()
                    .fullName(fullName)
                    .email(normalized)
                    .passwordHash(passwordEncoder.encode(rawPassword))
                    .role(role)
                    .active(true)
                    .build();
            UserAccount saved = userAccountRepository.save(user);
            log.info("Compte de démonstration créé : id={}, email={} ({})", saved.getId(), normalized, role);
            return saved;
        });
    }

    private CompanyAccount seedDemoCompanyIfAbsent() {
        return companyAccountRepository.findByTaxIdIce(DEMO_COMPANY_ICE).orElseGet(() -> {
            CompanyAccount company = CompanyAccount.builder()
                    .legalName("Atlas Distribution SARL")
                    .taxIdIce(DEMO_COMPANY_ICE)
                    .vatNumber("MA00123456")
                    .creditLimit(new BigDecimal("100000.00"))
                    .currentExposure(BigDecimal.ZERO)
                    .creditCheckMode(CreditCheckMode.WARN)
                    .status(CompanyAccountStatus.ACTIVE)
                    .build();
            CompanyAccount saved = companyAccountRepository.save(company);
            log.info("Entreprise B2B de démonstration créée : id={}, ice={}", saved.getId(), DEMO_COMPANY_ICE);
            return saved;
        });
    }

    private void seedDemoClientIfAbsent(UserAccount clientUser, CompanyAccount demoCompany) {
        if (clientRepository.existsByEmailIgnoreCase(DEMO_CLIENT_EMAIL)) {
            return;
        }
        Client client = Client.builder()
                .userId(clientUser != null ? clientUser.getId() : null)
                .companyId(demoCompany != null ? demoCompany.getId() : null)
                .fullName("Client Démo")
                .email(DEMO_CLIENT_EMAIL)
                .phone("+212600112233")
                .phoneE164("+212600112233")
                .phoneCountryIso("MA")
                .phoneVerified(true)
                .notificationPreference(NotificationPreference.BOTH)
                .active(true)
                .build();

        Address shipping = Address.builder()
                .street("12 Boulevard Zerktouni")
                .city("Casablanca")
                .postalCode("20000")
                .country("Maroc")
                .type(AddressType.SHIPPING)
                .validationStatus(AddressValidationStatus.VERIFIED)
                .latitude(33.589886)
                .longitude(-7.603869)
                .deliveryInstructions("Accueil entrepôt principal")
                .build();

        Address billing = Address.builder()
                .street("45 Avenue Hassan II")
                .city("Rabat")
                .postalCode("10000")
                .country("Maroc")
                .type(AddressType.BILLING)
                .validationStatus(AddressValidationStatus.VERIFIED)
                .latitude(34.020882)
                .longitude(-6.841650)
                .build();

        client.addAddress(shipping);
        client.addAddress(billing);

        Client saved = clientRepository.save(client);
        log.info("Profil client de démonstration créé : id={}, email={}, userId={}, companyId={}",
                saved.getId(), saved.getEmail(), saved.getUserId(), saved.getCompanyId());
    }
}
