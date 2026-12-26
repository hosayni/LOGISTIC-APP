package com.smartlogistics.client.config;

import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import com.smartlogistics.client.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        seedIfAbsent("Administrateur SmartLogistics", "admin@smartlogistics.com", "admin123", Role.ADMIN);
        seedIfAbsent("Client Démo", "client@smartlogistics.com", "client123", Role.CLIENT);
        seedIfAbsent("Chauffeur Démo", "driver@smartlogistics.com", "driver123", Role.DRIVER);
    }

    private void seedIfAbsent(String fullName, String email, String rawPassword, Role role) {
        String normalized = email.trim().toLowerCase();
        if (userAccountRepository.existsByEmailIgnoreCase(normalized)) {
            return;
        }
        UserAccount user = UserAccount.builder()
                .fullName(fullName)
                .email(normalized)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .active(true)
                .build();
        userAccountRepository.save(user);
        log.info("Compte de démonstration créé : {} ({})", normalized, role);
    }
}
