package com.smartlogistics.client.config;

import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import com.smartlogistics.client.repository.UserAccountRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@Profile("prod")
public class ProdAdminBootstrap implements CommandLineRunner {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final String bootstrapEmail;
    private final String bootstrapPassword;
    private final String bootstrapName;

    public ProdAdminBootstrap(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            @Value("${bootstrap.admin.email:${BOOTSTRAP_ADMIN_EMAIL:}}") String bootstrapEmail,
            @Value("${bootstrap.admin.password:${BOOTSTRAP_ADMIN_PASSWORD:}}") String bootstrapPassword,
            @Value("${bootstrap.admin.name:${BOOTSTRAP_ADMIN_NAME:Administrateur}}") String bootstrapName
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapEmail = bootstrapEmail;
        this.bootstrapPassword = bootstrapPassword;
        this.bootstrapName = bootstrapName;
    }

    @Override
    @Transactional
    public void run(String... args) {
        boolean hasAdmin = !userAccountRepository.findByRoleOrderByCreatedAtDesc(Role.ADMIN).isEmpty();
        if (hasAdmin) {
            return;
        }
        if (bootstrapEmail == null || bootstrapEmail.isBlank()
                || bootstrapPassword == null || bootstrapPassword.isBlank()) {
            throw new IllegalStateException(
                    "Aucun compte ADMIN présent en base production. Définissez BOOTSTRAP_ADMIN_EMAIL et BOOTSTRAP_ADMIN_PASSWORD.");
        }
        String normalizedEmail = bootstrapEmail.trim().toLowerCase();
        if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException(
                    "L'email BOOTSTRAP_ADMIN_EMAIL (" + normalizedEmail + ") existe déjà avec un autre rôle.");
        }
        String displayName = (bootstrapName == null || bootstrapName.isBlank())
                ? "Administrateur"
                : bootstrapName.trim();
        UserAccount admin = UserAccount.builder()
                .fullName(displayName)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(bootstrapPassword))
                .role(Role.ADMIN)
                .active(true)
                .build();
        userAccountRepository.save(admin);
        log.info("Compte administrateur initial de production créé : {}", normalizedEmail);
    }
}
