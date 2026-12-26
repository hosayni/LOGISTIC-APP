package com.smartlogistics.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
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
        filter = new JwtAuthenticationGatewayFilter(jwtService, new ObjectMapper(), tokenSessionService);
        admin = new UserAccount("1", "Admin", "admin@smartlogistics.com", "hash", Role.ADMIN);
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
    void filterShouldAllowValidTokenAndPropagateUserHeaders() {
        String token = jwtService.generateToken(admin);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build()
        );

        StepVerifier.create(filter.filter(exchange, ex -> {
            assertThat(ex.getRequest().getHeaders().getFirst(JwtAuthenticationGatewayFilter.HEADER_USER_EMAIL))
                    .isEqualTo("admin@smartlogistics.com");
            assertThat(ex.getRequest().getHeaders().getFirst(JwtAuthenticationGatewayFilter.HEADER_USER_ROLE))
                    .isEqualTo("ADMIN");
            return Mono.empty();
        })).verifyComplete();
    }

    @Test
    void filterShouldWorkWhenTokenSessionServiceIsNull() {
        JwtAuthenticationGatewayFilter fallbackFilter = new JwtAuthenticationGatewayFilter(jwtService, new ObjectMapper());
        String token = jwtService.generateToken(admin);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/clients")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build()
        );
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        StepVerifier.create(fallbackFilter.filter(exchange, ex -> {
            chainCalled.set(true);
            return Mono.empty();
        })).verifyComplete();

        assertThat(chainCalled.get()).isTrue();
    }
}
