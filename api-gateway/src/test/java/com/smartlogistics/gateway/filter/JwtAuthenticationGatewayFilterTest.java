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
    void planningAndDispatchRequireAnAdministrator() {
        var token = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));
        for (String path : new String[]{"/api/route-plans/dispatch", "/api/route-plans/hubs",
                "/api/shipments/planning", "/api/shipments/planning/1/review"}) {
            var exchange = MockServerWebExchange.from(MockServerHttpRequest.post(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());
            StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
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

    @Test
    void driverShouldBeBlockedFromDispatchOptimizeAndRescue() {
        String driverToken = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));

        for (String path : new String[]{"/api/route-plans/dispatch", "/api/route-plans/optimize", "/api/route-plans/5/rescue"}) {
            MockServerWebExchange ex = MockServerWebExchange.from(
                    MockServerHttpRequest.post(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                            .build()
            );
            StepVerifier.create(filter.filter(ex, e -> Mono.empty())).verifyComplete();
            assertThat(ex.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void clientShouldCancelOwnShipmentAndManageOwnAddressesWhileDriverCannotCancel() {
        String clientToken = jwtService.generateToken(new UserAccount(2L, "Client", "client@test.ma", Role.CLIENT));
        String driverToken = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));

        org.springframework.web.reactive.function.client.WebClient.Builder stubClientBuilder =
                org.springframework.web.reactive.function.client.WebClient.builder()
                        .exchangeFunction(req -> Mono.just(
                                org.springframework.web.reactive.function.client.ClientResponse.create(HttpStatus.OK)
                                        .header(HttpHeaders.CONTENT_TYPE, org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
                                        .body("42")
                                        .build()));
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        JwtAuthenticationGatewayFilter scopedFilter =
                new JwtAuthenticationGatewayFilter(jwtService, mapper, tokenSessionService);
        org.springframework.test.util.ReflectionTestUtils.setField(scopedFilter, "clientBuilder", stubClientBuilder);

        MockServerWebExchange clientCancel = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/shipments/1/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .build()
        );
        AtomicBoolean cancelAllowed = new AtomicBoolean(false);
        StepVerifier.create(scopedFilter.filter(clientCancel, e -> {
            cancelAllowed.set(true);
            assertThat(e.getRequest().getHeaders().getFirst("X-Client-Id")).isEqualTo("42");
            return Mono.empty();
        })).verifyComplete();
        assertThat(cancelAllowed.get()).isTrue();

        MockServerWebExchange driverCancel = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/shipments/1/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .build()
        );
        StepVerifier.create(filter.filter(driverCancel, e -> Mono.empty())).verifyComplete();
        assertThat(driverCancel.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange addAddr = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/clients/1/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .build()
        );
        AtomicBoolean addrAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(addAddr, e -> {
            addrAllowed.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(addrAllowed.get()).isTrue();

        MockServerWebExchange updateProfile = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/clients/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .build()
        );
        AtomicBoolean updateAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(updateProfile, e -> {
            updateAllowed.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(updateAllowed.get()).isTrue();
    }

    @Test
    void internalDriverLookupShouldBeForbiddenExternallyEvenForAdmin() {
        String adminToken = jwtService.generateToken(admin);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/drivers/internal/by-user/3")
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
    void simulatedPaymentRoutesEnforcePublicBypassRefundAdminOnlyAndDriverReadOnly() {
        String clientToken = jwtService.generateToken(new UserAccount(2L, "Client", "client@test.ma", Role.CLIENT));
        String driverToken = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));
        String adminToken = jwtService.generateToken(admin);

        // Public link bypasses JWT
        MockServerWebExchange pubGet = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/billing/public/pay/abc123token").build());
        AtomicBoolean pubAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(pubGet, e -> { pubAllowed.set(true); return Mono.empty(); })).verifyComplete();
        assertThat(pubAllowed.get()).isTrue();

        // Refund forbidden for CLIENT and DRIVER, allowed for ADMIN
        for (String tok : new String[]{clientToken, driverToken}) {
            MockServerWebExchange ref = MockServerWebExchange.from(
                    MockServerHttpRequest.post("/api/billing/payments/5/refund")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tok).build());
            StepVerifier.create(filter.filter(ref, e -> Mono.empty())).verifyComplete();
            assertThat(ref.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }
        MockServerWebExchange adminRef = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/billing/payments/5/refund")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken).build());
        AtomicBoolean adminRefAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(adminRef, e -> { adminRefAllowed.set(true); return Mono.empty(); })).verifyComplete();
        assertThat(adminRefAllowed.get()).isTrue();

        // DRIVER read-only on /api/billing/payments/shipment/{id}, blocked on POST /api/billing/payments
        MockServerWebExchange drvGet = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/billing/payments/shipment/12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken).build());
        AtomicBoolean drvGetAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(drvGet, e -> { drvGetAllowed.set(true); return Mono.empty(); })).verifyComplete();
        assertThat(drvGetAllowed.get()).isTrue();

        MockServerWebExchange drvPost = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/billing/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken).build());
        StepVerifier.create(filter.filter(drvPost, e -> Mono.empty())).verifyComplete();
        assertThat(drvPost.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void deleteDriverShouldBeAdminOnly() {
        String driverToken = jwtService.generateToken(new UserAccount(3L, "Driver", "driver@test.ma", Role.DRIVER));
        String adminToken = jwtService.generateToken(admin);

        MockServerWebExchange driverReq = MockServerWebExchange.from(
                MockServerHttpRequest.delete("/api/drivers/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken).build());
        StepVerifier.create(filter.filter(driverReq, e -> Mono.empty())).verifyComplete();
        assertThat(driverReq.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange adminReq = MockServerWebExchange.from(
                MockServerHttpRequest.delete("/api/drivers/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken).build());
        AtomicBoolean adminAllowed = new AtomicBoolean(false);
        StepVerifier.create(filter.filter(adminReq, e -> {
            adminAllowed.set(true);
            return Mono.empty();
        })).verifyComplete();
        assertThat(adminAllowed.get()).isTrue();
    }
}
