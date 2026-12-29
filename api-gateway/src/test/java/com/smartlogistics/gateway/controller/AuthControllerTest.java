package com.smartlogistics.gateway.controller;

import com.smartlogistics.gateway.dto.AuthResponse;
import com.smartlogistics.gateway.dto.LoginRequest;
import com.smartlogistics.gateway.dto.LogoutRequest;
import com.smartlogistics.gateway.dto.RefreshTokenRequest;
import com.smartlogistics.gateway.dto.RegisterRequest;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.TokenSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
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
        jwtService = new JwtService(
                TEST_SECRET,
                JwtService.DEFAULT_ACCESS_EXPIRATION_MS,
                JwtService.DEFAULT_REFRESH_EXPIRATION_MS
        );
        tokenSessionService = new TokenSessionService(null, false);
        ExchangeFunction stubExchange = request -> {
            String path = request.url().getPath();
            if (path.equals("/api/users") || path.equals("/api/users/authenticate")) {
                String json = """
                        {"id":7,"email":"alice@test.ma","fullName":"Alice Test","role":"CLIENT"}
                        """;
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body(json)
                        .build());
            }
            if (path.equals("/api/users/7")) {
                String json = """
                        {"id":7,"email":"alice@test.ma","fullName":"Alice Test","role":"CLIENT","active":true}
                        """;
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body(json)
                        .build());
            }
            return Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build());
        };
        WebClient.Builder webClientBuilder = WebClient.builder().exchangeFunction(stubExchange);
        authController = new AuthController(webClientBuilder, jwtService, tokenSessionService);
    }

    @Test
    void registerAndLoginShouldIssueAccessAndRefreshTokensWithUserId() {
        StepVerifier.create(authController.register(new RegisterRequest("Alice Test", "alice@test.ma", "secret123", Role.CLIENT)))
                .assertNext(resp -> {
                    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                    AuthResponse body = (AuthResponse) resp.getBody();
                    assertThat(body).isNotNull();
                    assertThat(body.userId()).isEqualTo(7L);
                    assertThat(body.token()).isNotBlank();
                    assertThat(body.refreshToken()).isNotBlank();
                    assertThat(body.expiresIn()).isEqualTo(900L);
                    assertThat(jwtService.extractUserId(body.token())).isEqualTo(7L);
                })
                .verifyComplete();

        StepVerifier.create(authController.login(new LoginRequest("alice@test.ma", "secret123")))
                .assertNext(resp -> {
                    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
                    AuthResponse body = (AuthResponse) resp.getBody();
                    assertThat(body).isNotNull();
                    assertThat(body.userId()).isEqualTo(7L);
                    assertThat(jwtService.isAccessTokenValid(body.token())).isTrue();
                    assertThat(jwtService.isRefreshTokenValid(body.refreshToken())).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void loginShouldReturn401WhenClientServiceRejectsCredentials() {
        WebClient.Builder failingBuilder = WebClient.builder().exchangeFunction(req ->
                Mono.just(ClientResponse.create(HttpStatus.UNAUTHORIZED)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"message\":\"invalid\"}")
                        .build())
        );
        AuthController failingController = new AuthController(failingBuilder, jwtService, tokenSessionService);

        StepVerifier.create(failingController.login(new LoginRequest("bad@test.ma", "wrong")))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();
    }

    @Test
    void refreshShouldRotatePreserveUserIdAndDetectReuseByInvalidatingWholeSession() {
        ResponseEntity<Object> loginResp = authController.login(new LoginRequest("alice@test.ma", "secret123")).block();
        assertThat(loginResp).isNotNull();
        AuthResponse initial = (AuthResponse) loginResp.getBody();
        assertThat(initial).isNotNull();

        ResponseEntity<Object> firstRefreshResp = authController.refresh(new RefreshTokenRequest(initial.refreshToken())).block();
        assertThat(firstRefreshResp).isNotNull();
        assertThat(firstRefreshResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        AuthResponse rotated = (AuthResponse) firstRefreshResp.getBody();
        assertThat(rotated).isNotNull();
        assertThat(rotated.userId()).isEqualTo(7L);
        assertThat(rotated.refreshToken()).isNotEqualTo(initial.refreshToken());

        // Reuse of the old revoked refresh token invalidates the entire session family
        StepVerifier.create(authController.refresh(new RefreshTokenRequest(initial.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();

        StepVerifier.create(authController.refresh(new RefreshTokenRequest(rotated.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();
    }

    @Test
    void logoutShouldBlacklistAccessJtiAndRevokeRefreshToken() {
        ResponseEntity<Object> loginResp = authController.login(new LoginRequest("alice@test.ma", "secret123")).block();
        assertThat(loginResp).isNotNull();
        AuthResponse initial = (AuthResponse) loginResp.getBody();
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

    @Test
    void refreshShouldRejectDisabledUserAndRevokeSession() {
        ResponseEntity<Object> loginResp = authController.login(new LoginRequest("alice@test.ma", "secret123")).block();
        AuthResponse initial = (AuthResponse) loginResp.getBody();
        assertThat(initial).isNotNull();

        WebClient.Builder disabledBuilder = WebClient.builder().exchangeFunction(req -> {
            if (req.url().getPath().equals("/api/users/7")) {
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"id\":7,\"email\":\"alice@test.ma\",\"fullName\":\"Alice Test\",\"role\":\"CLIENT\",\"active\":false}")
                        .build());
            }
            return Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build());
        });
        AuthController disabledController = new AuthController(disabledBuilder, jwtService, tokenSessionService);

        StepVerifier.create(disabledController.refresh(new RefreshTokenRequest(initial.refreshToken())))
                .assertNext(resp -> assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED))
                .verifyComplete();
    }

    @Test
    void refreshShouldPropagateUpdatedRoleFromClientService() {
        ResponseEntity<Object> loginResp = authController.login(new LoginRequest("alice@test.ma", "secret123")).block();
        AuthResponse initial = (AuthResponse) loginResp.getBody();
        assertThat(initial).isNotNull();

        WebClient.Builder promotedBuilder = WebClient.builder().exchangeFunction(req -> {
            if (req.url().getPath().equals("/api/users/7")) {
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"id\":7,\"email\":\"alice@test.ma\",\"fullName\":\"Alice Promoted\",\"role\":\"DRIVER\",\"active\":true}")
                        .build());
            }
            return Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build());
        });
        AuthController promotedController = new AuthController(promotedBuilder, jwtService, tokenSessionService);

        StepVerifier.create(promotedController.refresh(new RefreshTokenRequest(initial.refreshToken())))
                .assertNext(resp -> {
                    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
                    AuthResponse refreshed = (AuthResponse) resp.getBody();
                    assertThat(refreshed).isNotNull();
                    assertThat(refreshed.role()).isEqualTo(Role.DRIVER);
                    assertThat(refreshed.fullName()).isEqualTo("Alice Promoted");
                })
                .verifyComplete();
    }
}
