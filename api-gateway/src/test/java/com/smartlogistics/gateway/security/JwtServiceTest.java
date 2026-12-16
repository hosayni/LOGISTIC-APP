package com.smartlogistics.gateway.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "U21hcnRMb2dpc3RpY3NTZWNyZXRLZXlGb3JKV1RUb2tlbkdlbmVyYXRpb24yMDI2U2VjdXJlS2V5MTIzNDU2";

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(TEST_SECRET, 3600000L);
    }

    @Test
    void generateAndValidateTokenShouldExposeEmailAndRole() {
        UserAccount account = new UserAccount(
                "user-1",
                "Alice Admin",
                "alice@smartlogistics.com",
                "hashed",
                Role.ADMIN
        );

        String token = jwtService.generateToken(account);

        assertThat(token).isNotBlank();
        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractEmail(token)).isEqualTo("alice@smartlogistics.com");
        assertThat(jwtService.extractRole(token)).isEqualTo("ADMIN");
    }

    @Test
    void invalidOrExpiredTokenShouldBeRejected() {
        assertThat(jwtService.isTokenValid("not.a.valid.jwt")).isFalse();

        JwtService expiredJwtService = new JwtService(TEST_SECRET, -1000L);
        UserAccount account = new UserAccount(
                "user-2",
                "Client Test",
                "client@smartlogistics.com",
                "hashed",
                Role.CLIENT
        );
        String expiredToken = expiredJwtService.generateToken(account);

        assertThat(jwtService.isTokenValid(expiredToken)).isFalse();
    }
}
