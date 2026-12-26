package com.smartlogistics.gateway.controller;

import com.smartlogistics.gateway.dto.AuthResponse;
import com.smartlogistics.gateway.dto.LoginRequest;
import com.smartlogistics.gateway.dto.LogoutRequest;
import com.smartlogistics.gateway.dto.RefreshTokenRequest;
import com.smartlogistics.gateway.dto.RegisterRequest;
import com.smartlogistics.gateway.security.InMemoryUserStore;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.TokenSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

class AuthControllerTest {

    private static final String TEST_SECRET =
            "U21hcnRMb2dpc3RpY3NTZWNyZXRLZXlGb3JKV1RUb2tlbkdlbmVyYXRpb24yMDI2U2VjdXJlS2V5MTIzNDU2";

    private AuthController authController;
    private JwtService jwtService;
    private TokenSessionService tokenSessionService;

    @BeforeEach
    void setUp() {
        InMemoryUserStore userStore = new InMemoryUserStore();
        jwtService = new JwtService(TEST_SECRET, JwtService.DEFAULT_ACCESS_EXPIRATION_MS, JwtService.DEFAULT_REFRESH_EXPIRATION_MS);
        tokenSessionService = new TokenSessionService(null, false);
        authController = new AuthController(userStore, jwtService, tokenSessionService);
    }

    @Test
    void loginShouldIssueAccessAndRefreshTokens() {
        StepVerifier.create(authController.register(new RegisterRequest("Alice Test", "alice@test.ma", "secret123", Role.CLIENT)))
                .assertNext(resp -> {
                    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                    AuthResponse body = (AuthResponse) resp.getBody();
                    assertThat(body).isNotNull();
                    assertThat(body.token()).isNotBlank();
                    assertThat(body.refreshToken()).isNotBlank();
                    assertThat(body.expiresIn()).isEqualTo(900L);
                })
                .verifyComplete();

        StepVerifier.create(authController.login(new LoginRequest("alice@test.ma", "secret123")))
                .assertNext(resp -> {
                    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
                    AuthResponse body = (AuthResponse) resp.getBody();
                    assertThat(body).isNotNull();
                    assertThat(jwtService.isAccessTokenValid(body.token())).isTrue();
                    assertThat(jwtService.isRefreshTokenValid(body.refreshToken())).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void refreshShouldRotateAndDetectReuseByInvalidatingWholeSession() {
        ResponseEntity<?> loginResp = authController.register(
                new RegisterRequest("Bob Test", "bob@test.ma", "secret123", Role.CLIENT)
        ).block();
        assertThat(loginResp).isNotNull();
        AuthResponse initial = (AuthResponse) loginResp.getBody();
        assertThat(initial).isNotNull();

        // First rotation succeeds
        ResponseEntity<?> firstRefreshResp = authController.refresh(new RefreshTokenRequest(initial.refreshToken())).block();
        assertThat(firstRefreshResp).isNotNull();
        assertThat(firstRefreshResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        AuthResponse rotated = (AuthResponse) firstRefreshResp.getBody();
        assertThat(rotated).isNotNull();
        assertThat(rotated.refreshToken()).isNotEqualTo(initial.refreshToken());

        // Reusing the old revoked refresh token must fail AND invalidate the entire session
        StepVerifier.create(authController.refresh(new RefreshTokenRequest(initial.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();

        // Even the newly rotated token from the compromised family is now rejected
        StepVerifier.create(authController.refresh(new RefreshTokenRequest(rotated.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();
    }

    @Test
    void logoutShouldBlacklistAccessJtiAndRevokeRefreshToken() {
        ResponseEntity<?> regResp = authController.register(
                new RegisterRequest("Clara Test", "clara@test.ma", "secret123", Role.DRIVER)
        ).block();
        assertThat(regResp).isNotNull();
        AuthResponse initial = (AuthResponse) regResp.getBody();
        assertThat(initial).isNotNull();

        String accessJti = jwtService.extractJti(initial.token());

        StepVerifier.create(authController.logout("Bearer " + initial.token(), new LogoutRequest(initial.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT))
                .verifyComplete();

        StepVerifier.create(tokenSessionService.isAccessTokenBlacklisted(accessJti))
                .expectNext(true)
                .verifyComplete();

        StepVerifier.create(authController.currentUser("Bearer " + initial.token()))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();

        StepVerifier.create(authController.refresh(new RefreshTokenRequest(initial.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();
    }
}
