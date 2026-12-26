package com.smartlogistics.gateway.config;

import com.smartlogistics.gateway.filter.JwtAuthenticationGatewayFilter;
import com.smartlogistics.gateway.security.JwtService;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

@Configuration
public class RateLimiterConfig {

    @Primary
    @Bean("ipKeyResolver")
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(resolveClientIp(exchange.getRequest()));
    }

    @Bean("jwtSubjectKeyResolver")
    public KeyResolver jwtSubjectKeyResolver(JwtService jwtService) {
        return exchange -> {
            ServerHttpRequest request = exchange.getRequest();
            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                if (jwtService.isAccessTokenValid(token)) {
                    String subject = jwtService.extractEmail(token);
                    if (subject != null && !subject.isBlank()) {
                        return Mono.just("user:" + subject);
                    }
                }
            }
            String userHeader = request.getHeaders().getFirst(JwtAuthenticationGatewayFilter.HEADER_USER_EMAIL);
            if (userHeader != null && !userHeader.isBlank()) {
                return Mono.just("user:" + userHeader);
            }
            return Mono.just("ip:" + resolveClientIp(request));
        };
    }

    private String resolveClientIp(ServerHttpRequest request) {
        String forwardedFor = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        if (remoteAddress != null && remoteAddress.getAddress() != null) {
            return remoteAddress.getAddress().getHostAddress();
        }
        return "unknown";
    }
}
