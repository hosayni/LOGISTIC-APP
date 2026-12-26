package com.smartlogistics.gateway.config;

import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.test.StepVerifier;

import java.net.InetSocketAddress;

class RateLimiterConfigTest {

    private static final String TEST_SECRET =
            "U21hcnRMb2dpc3RpY3NTZWNyZXRLZXlGb3JKV1RUb2tlbkdlbmVyYXRpb24yMDI2U2VjdXJlS2V5MTIzNDU2";

    private final RateLimiterConfig config = new RateLimiterConfig();
    private final JwtService jwtService = new JwtService(TEST_SECRET, JwtService.DEFAULT_ACCESS_EXPIRATION_MS);

    @Test
    void ipKeyResolverShouldPreferFirstForwardedForIp() {
        KeyResolver resolver = config.ipKeyResolver();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .header("X-Forwarded-For", "203.0.113.10, 10.0.0.1")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 12345))
                        .build()
        );

        StepVerifier.create(resolver.resolve(exchange))
                .expectNext("203.0.113.10")
                .verifyComplete();
    }

    @Test
    void ipKeyResolverShouldFallbackToRemoteAddress() {
        KeyResolver resolver = config.ipKeyResolver();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .remoteAddress(new InetSocketAddress("192.168.1.50", 54321))
                        .build()
        );

        StepVerifier.create(resolver.resolve(exchange))
                .expectNext("192.168.1.50")
                .verifyComplete();
    }

    @Test
    void jwtSubjectKeyResolverShouldExtractSubjectFromBearerToken() {
        KeyResolver resolver = config.jwtSubjectKeyResolver(jwtService);
        UserAccount user = new UserAccount("1", "Driver", "driver@smartlogistics.com", "hash", Role.DRIVER);
        String token = jwtService.generateToken(user);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/shipments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build()
        );

        StepVerifier.create(resolver.resolve(exchange))
                .expectNext("user:driver@smartlogistics.com")
                .verifyComplete();
    }

    @Test
    void jwtSubjectKeyResolverShouldFallbackToIpWhenNoValidToken() {
        KeyResolver resolver = config.jwtSubjectKeyResolver(jwtService);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/shipments")
                        .header("X-Forwarded-For", "198.51.100.7")
                        .build()
        );

        StepVerifier.create(resolver.resolve(exchange))
                .expectNext("ip:198.51.100.7")
                .verifyComplete();
    }
}
