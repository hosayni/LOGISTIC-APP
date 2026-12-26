package com.smartlogistics.gateway.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "U21hcnRMb2dpc3RpY3NTZWNyZXRLZXlGb3JKV1RUb2tlbkdlbmVyYXRpb24yMDI2U2VjdXJlS2V5MTIzNDU2";

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(TEST_SECRET, JwtService.DEFAULT_ACCESS_EXPIRATION_MS);
    }

    @Test
    void generateAndValidateTokenShouldExposeUserIdEmailRoleFullNameAndUniqueJti() {
        UserAccount account = new UserAccount(
                42L,
                "Alice Admin",
                "alice@smartlogistics.com",
                Role.ADMIN
        );

        String token1 = jwtService.generateToken(account);
        String token2 = jwtService.generateToken(account);

        assertThat(token1).isNotBlank();
        assertThat(jwtService.isTokenValid(token1)).isTrue();
        assertThat(jwtService.isAccessTokenValid(token1)).isTrue();
        assertThat(jwtService.isRefreshTokenValid(token1)).isFalse();
        assertThat(jwtService.extractUserId(token1)).isEqualTo(42L);
        assertThat(jwtService.extractEmail(token1)).isEqualTo("alice@smartlogistics.com");
        assertThat(jwtService.extractFullName(token1)).isEqualTo("Alice Admin");
        assertThat(jwtService.extractRole(token1)).isEqualTo("ADMIN");
        assertThat(jwtService.extractTokenType(token1)).isEqualTo(JwtService.TOKEN_TYPE_ACCESS);
        assertThat(jwtService.extractJti(token1)).isNotBlank();
        assertThat(jwtService.extractJti(token1)).isNotEqualTo(jwtService.extractJti(token2));
        assertThat(jwtService.extractRemainingTtl(token1))
                .isGreaterThan(Duration.ofMinutes(14))
                .isLessThanOrEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void generateRefreshTokenShouldHaveSevenDayTtlUserIdAndFamilyId() {
        UserAccount account = new UserAccount(
                42L,
                "Alice Admin",
                "alice@smartlogistics.com",
                Role.ADMIN
        );

        String refresh = jwtService.generateRefreshToken(account, "family-123");

        assertThat(jwtService.isRefreshTokenValid(refresh)).isTrue();
        assertThat(jwtService.isAccessTokenValid(refresh)).isFalse();
        assertThat(jwtService.extractTokenType(refresh)).isEqualTo(JwtService.TOKEN_TYPE_REFRESH);
        assertThat(jwtService.extractUserId(refresh)).isEqualTo(42L);
        assertThat(jwtService.extractFamilyId(refresh)).isEqualTo("family-123");
        assertThat(jwtService.extractJti(refresh)).isNotBlank();
        assertThat(jwtService.extractRemainingTtl(refresh))
                .isGreaterThan(Duration.ofDays(6))
                .isLessThanOrEqualTo(Duration.ofDays(7));
    }

    @Test
    void invalidOrExpiredTokenShouldBeRejected() {
        assertThat(jwtService.isTokenValid("not.a.valid.jwt")).isFalse();

        JwtService expiredJwtService = new JwtService(TEST_SECRET, -1000L);
        UserAccount account = new UserAccount(
                2L,
                "Client Test",
                "client@smartlogistics.com",
                Role.CLIENT
        );
        String expiredToken = expiredJwtService.generateToken(account);

        assertThat(jwtService.isTokenValid(expiredToken)).isFalse();
        assertThat(jwtService.isAccessTokenValid(expiredToken)).isFalse();
    }
}
