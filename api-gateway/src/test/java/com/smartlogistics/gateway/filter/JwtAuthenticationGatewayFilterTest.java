package com.smartlogistics.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.TokenSessionService;
import com.smartlogistics.gateway.security.UserAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationGatewayFilterTest {

    private static final String TEST_SECRET =
            "U21hcnRMb2dpc3RpY3NTZWNyZXRLZXlGb3JKV1RUb2tlbkdlbmVyYXRpb24yMDI2U2VjdXJlS2V5MTIzNDU2";

    private JwtService jwtService;
    private TokenSessionService tokenSessionService;
    private JwtAuthenticationGatewayFilter filter;
    private UserAccount admin;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(TEST_SECRET, JwtService.DEFAULT_ACCESS_EXPIRATION_MS);
        tokenSessionService = new TokenSessionService(null, false);
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        filter = new JwtAuthenticationGatewayFilter(jwtService, mapper, tokenSessionService);
        admin = new UserAccount(1L, "Admin", "admin@smartlogistics.com", Role.ADMIN);
    }

    @Test
    void filterShouldRejectBlacklistedJtiWith401() {
        String token = jwtService.generateToken(admin);
        String jti = jwtService.extractJti(token);
        tokenSessionService.blacklistAccessToken(jti, Duration.ofMinutes(10)).block();

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build()
        );
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(chainCalled.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void filterShouldRejectRefreshTokenUsedAsBearerAccessToken() {
        String refreshToken = jwtService.generateRefreshToken(admin);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken)
                        .build()
        );

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void publicTrackingRouteShouldBeAccessibleWithoutJwt() {
        String token = "a".repeat(43);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tracking/public/" + token + "/stream").build()
        );
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        StepVerifier.create(filter.filter(exchange, ex -> {
            chainCalled.set(true);
            return Mono.empty();
        })).verifyComplete();

        assertThat(chainCalled.get()).isTrue();
    }

    @Test
    void externalAccessToUsersAuthenticateShouldBeForbiddenEvenForAdmin() {
        String adminToken = jwtService.generateToken(admin);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/users/authenticate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .build()
        );
        AtomicBoolean chained = new AtomicBoolean(false);

        StepVerifier.create(filter.filter(exchange, ex -> {
            chained.set(true);
            return Mono.empty();
        })).verifyComplete();

        assertThat(chained.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void usersEndpointShouldBeForbiddenForClientAndDriverAndAllowedForAdminWithUserId() {
        String clientToken = jwtService.generateToken(new UserAccount(2L, "Client", "client@test.ma", Role.CLIENT));
        String driverToken = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));
        String adminToken = jwtService.generateToken(admin);

        for (String token : new String[]{clientToken, driverToken}) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.get("/api/users")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .build()
            );
            StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        MockServerWebExchange adminExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .build()
        );
        AtomicBoolean adminAllowed = new AtomicBoolean(false);

        StepVerifier.create(filter.filter(adminExchange, ex -> {
            adminAllowed.set(true);
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("1");
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Email")).isEqualTo("admin@smartlogistics.com");
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Role")).isEqualTo("ADMIN");
            return Mono.empty();
        })).verifyComplete();

        assertThat(adminAllowed.get()).isTrue();
    }

    @Test
    void clientWriteEndpointsShouldBeAdminOnly() {
        String clientToken = jwtService.generateToken(new UserAccount(2L, "Client", "client@test.ma", Role.CLIENT));
        MockServerWebExchange postExchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .build()
        );
        StepVerifier.create(filter.filter(postExchange, ex -> Mono.empty())).verifyComplete();
        assertThat(postExchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange getExchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .build()
        );
        AtomicBoolean readAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(getExchange, ex -> {
            readAllowed.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(readAllowed.get()).isTrue();
    }

    @Test
    void filterShouldAllowValidTokenAndWorkWhenTokenSessionServiceIsNull() {
        JwtAuthenticationGatewayFilter fallbackFilter = new JwtAuthenticationGatewayFilter(jwtService, new ObjectMapper());
        String token = jwtService.generateToken(admin);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build()
        );
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        StepVerifier.create(fallbackFilter.filter(exchange, ex -> {
            chainCalled.set(true);
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("1");
            return Mono.empty();
        })).verifyComplete();

        assertThat(chainCalled.get()).isTrue();
    }

    @Test
    void driverShouldOnlyReadVehiclesAndSubmitInspectionsNotMutateFleet() {
        String driverToken = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));

        MockServerWebExchange patchStatus = MockServerWebExchange.from(
                MockServerHttpRequest.patch("/api/vehicles/4/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .build()
        );
        StepVerifier.create(filter.filter(patchStatus, ex -> Mono.empty())).verifyComplete();
        assertThat(patchStatus.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange postVehicle = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .build()
        );
        StepVerifier.create(filter.filter(postVehicle, ex -> Mono.empty())).verifyComplete();
        assertThat(postVehicle.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange getVehicles = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/vehicles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .build()
        );
        AtomicBoolean getAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(getVehicles, ex -> {
            getAllowed.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(getAllowed.get()).isTrue();

        MockServerWebExchange postInspection = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/vehicles/4/inspections")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .build()
        );
        AtomicBoolean inspectionAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(postInspection, ex -> {
            inspectionAllowed.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(inspectionAllowed.get()).isTrue();
    }

    @Test
    void publicTrackingInvalidTokenShouldBypassJwtSoServiceReturns404() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/tracking/public/invalid-token").build()
        );
        AtomicBoolean chained = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(exchange, ex -> {
            chained.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(chained.get()).isTrue();
    }
}
