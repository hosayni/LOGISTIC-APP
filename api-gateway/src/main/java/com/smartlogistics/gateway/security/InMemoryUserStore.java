package com.smartlogistics.gateway.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryUserStore {

    private final ConcurrentHashMap<String, UserAccount> usersByEmail = new ConcurrentHashMap<>();
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public InMemoryUserStore() {
        seedDemoUser("Administrateur SmartLogistics", "admin@smartlogistics.com", "admin123", Role.ADMIN);
        seedDemoUser("Client Démo", "client@smartlogistics.com", "client123", Role.CLIENT);
        seedDemoUser("Chauffeur Démo", "driver@smartlogistics.com", "driver123", Role.DRIVER);
    }

    private void seedDemoUser(String fullName, String email, String rawPassword, Role role) {
        String normalized = normalizeEmail(email);
        usersByEmail.put(normalized, new UserAccount(
                UUID.randomUUID().toString(),
                fullName,
                normalized,
                passwordEncoder.encode(rawPassword),
                role
        ));
    }

    public Optional<UserAccount> findByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(usersByEmail.get(normalizeEmail(email)));
    }

    public boolean existsByEmail(String email) {
        return email != null && usersByEmail.containsKey(normalizeEmail(email));
    }

    public UserAccount register(String fullName, String email, String rawPassword, Role role) {
        String normalized = normalizeEmail(email);
        UserAccount created = new UserAccount(
                UUID.randomUUID().toString(),
                fullName.trim(),
                normalized,
                passwordEncoder.encode(rawPassword),
                role != null ? role : Role.CLIENT
        );
        UserAccount existing = usersByEmail.putIfAbsent(normalized, created);
        if (existing != null) {
            throw new IllegalStateException("Un compte existe déjà avec cet email : " + normalized);
        }
        return created;
    }

    public boolean matchesPassword(String rawPassword, String encodedPassword) {
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
