package com.smartlogistics.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.gateway.dto.GatewayErrorResponse;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.TokenSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Set;

@Component
public class JwtAuthenticationGatewayFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_EMAIL = "X-User-Email";
    public static final String HEADER_USER_ROLE = "X-User-Role";

    private static final Set<HttpMethod> CLIENT_WRITE_METHODS =
            Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE, HttpMethod.PATCH);

    @Autowired
    private org.springframework.web.reactive.function.client.WebClient.Builder clientBuilder;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final TokenSessionService tokenSessionService;

    public JwtAuthenticationGatewayFilter(JwtService jwtService, ObjectMapper objectMapper) {
        this(jwtService, objectMapper, null);
    }

    @Autowired
    public JwtAuthenticationGatewayFilter(
            JwtService jwtService,
            ObjectMapper objectMapper,
            @Autowired(required = false) TokenSessionService tokenSessionService
    ) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
        this.tokenSessionService = tokenSessionService;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        if (method == HttpMethod.OPTIONS
                || isPublicPath(path)
                || (method == HttpMethod.POST && "/api/billing/webhooks/sandbox-payment".equals(path))
                || (method == HttpMethod.GET && path.startsWith("/api/tracking/public/"))
                || ((method == HttpMethod.GET || method == HttpMethod.POST) && path.startsWith("/api/billing/public/pay/"))) {
            ServerHttpRequest sanitized = request.mutate()
                    .headers(headers -> {
                        headers.remove("X-Client-Id");
                        headers.remove(HEADER_USER_ID);
                        headers.remove(HEADER_USER_EMAIL);
                        headers.remove(HEADER_USER_ROLE);
                    })
                    .build();
            return chain.filter(exchange.mutate().request(sanitized).build());
        }

        if (isInternalOnlyPath(path)) {
            return writeErrorResponse(
                    exchange,
                    HttpStatus.FORBIDDEN,
                    "Accès externe interdit sur cet endpoint interne"
            );
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, "Token JWT manquant ou invalide");
        }

        String token = authHeader.substring(7);
        if (!jwtService.isAccessTokenValid(token)) {
            return writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, "Token JWT invalide ou expiré");
        }

        String jti = jwtService.extractJti(token);
        Mono<Boolean> blacklistedCheck = tokenSessionService == null
                ? Mono.just(false)
                : tokenSessionService.isAccessTokenBlacklisted(jti);

        return blacklistedCheck.flatMap(blacklisted -> {
            if (Boolean.TRUE.equals(blacklisted)) {
                return writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, "Token JWT révoqué");
            }

            Long userId = jwtService.extractUserId(token);
            String email = jwtService.extractEmail(token);
            String roleName = jwtService.extractRole(token);

            Role role;
            try {
                role = Role.valueOf(roleName);
            } catch (IllegalArgumentException | NullPointerException ex) {
                return writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, "Rôle JWT invalide");
            }

            if (!isAuthorized(path, method, role)) {
                return writeErrorResponse(
                        exchange,
                        HttpStatus.FORBIDDEN,
                        "Accès refusé pour le rôle " + role.name() + " sur " + path
                );
            }

            ServerHttpRequest mutatedRequest = request.mutate()
                    .headers(headers -> {
                        headers.remove(HEADER_USER_ID);
                        headers.remove(HEADER_USER_EMAIL);
                        headers.remove(HEADER_USER_ROLE);
                        if (userId != null) {
                            headers.set(HEADER_USER_ID, String.valueOf(userId));
                        }
                        headers.set(HEADER_USER_EMAIL, email);
                        headers.set(HEADER_USER_ROLE, role.name());
                    })
                    .build();

            if (role == Role.CLIENT && (path.startsWith("/api/shipments")
                    || path.startsWith("/api/invoices")
                    || path.startsWith("/api/billing/payments")
                    || (path.startsWith("/api/tracking") && !path.startsWith("/api/tracking/public/")))) {
                if (userId == null) return writeErrorResponse(exchange, HttpStatus.FORBIDDEN, "Compte non lié");
                return clientBuilder.clone().build().get().uri("http://client-service/api/clients/internal/user/{id}", userId)
                        .retrieve().bodyToMono(Long.class).timeout(java.time.Duration.ofSeconds(4))
                        .defaultIfEmpty(0L)
                        .onErrorReturn(org.springframework.web.reactive.function.client.WebClientResponseException.NotFound.class, 0L)
                        .flatMap(clientId -> {
                            if (clientId <= 0) return writeErrorResponse(exchange, HttpStatus.FORBIDDEN, "Profil client absent");
                            ServerHttpRequest scoped = mutatedRequest.mutate()
                                    .headers(h -> h.set("X-Client-Id", clientId.toString())).build();
                            return chain.filter(exchange.mutate().request(scoped).build());
                        });
            }
            return chain.filter(exchange.mutate().request(mutatedRequest).build());
        });
    }

    private boolean isPublicPath(String path) {
        return path.startsWith("/api/auth/") || path.startsWith("/actuator/");
    }

    private boolean isInternalOnlyPath(String path) {
        if (path.startsWith("/api/billing/internal/")
                || path.startsWith("/api/shipments/internal/")
                || path.startsWith("/api/clients/internal/")
                || path.startsWith("/api/drivers/internal/")
                || path.startsWith("/api/billing/cod/internal/")) return true;
        return path.equals("/api/users/authenticate") || path.startsWith("/api/users/authenticate/");
    }

    private boolean isAuthorized(String path, HttpMethod method, Role role) {
        if (path.startsWith("/api/users")) {
            return role == Role.ADMIN;
        }
        if (role == Role.ADMIN) {
            return true;
        }
        if (path.startsWith("/api/route-plans/") || path.startsWith("/api/shipments/planning")) return false;
        if (path.equals("/api/shipments") || path.startsWith("/api/shipments/")) {
            if (path.endsWith("/cancel")) {
                return role == Role.CLIENT;
            }
            if (path.endsWith("/status") || path.endsWith("/cod")
                    || path.contains("/returns/") || path.endsWith("/bulk-import")) {
                return false;
            }
        }
        if (role == Role.DRIVER && path.startsWith("/api/shipments")
                && method != HttpMethod.GET && !path.equals("/api/shipments/scans")) return false;
        if (path.startsWith("/api/assignments") && (path.equals("/api/assignments")
                || path.endsWith("/reassign") || path.endsWith("/cancel"))) return false;
        if (path.startsWith("/api/route-plans/dispatch")
                || path.startsWith("/api/route-plans/optimize")
                || path.matches("/api/route-plans/[^/]+/rescue")) {
            return false;
        }
        if (path.startsWith("/api/clients")) {
            if (role != Role.CLIENT) {
                return false;
            }
            if (method == HttpMethod.POST && path.equals("/api/clients/addresses/validate")) {
                return true;
            }
            if (method == HttpMethod.PUT && path.matches("/api/clients/[0-9]+")) {
                return true;
            }
            if (method == HttpMethod.POST && path.matches("/api/clients/[0-9]+/addresses")) {
                return true;
            }
            if (CLIENT_WRITE_METHODS.contains(method)) {
                return false;
            }
            return true;
        }
        if (method == HttpMethod.POST && (path.equals("/api/tracking/events")
                || path.matches("/api/tracking/shipment/[0-9]+/public-token"))) {
            return false;
        }
        if (path.startsWith("/api/shipments") || path.startsWith("/api/tracking")) {
            return Set.of(Role.CLIENT, Role.DRIVER).contains(role);
        }
        if (path.startsWith("/api/vehicles")) {
            if (role != Role.DRIVER) {
                return false;
            }
            if (method == HttpMethod.GET) {
                return true;
            }
            return method == HttpMethod.POST && path.matches("/api/vehicles/[0-9]+/inspections");
        }
        if (path.startsWith("/api/maintenance-schedules") || path.startsWith("/api/work-orders")) {
            return false;
        }
        if (path.startsWith("/api/drivers") && method == HttpMethod.DELETE) {
            return false;
        }
        if (path.startsWith("/api/drivers")
                || path.startsWith("/api/assignments")
                || path.startsWith("/api/route-plans")) {
            return role == Role.DRIVER;
        }
        if (path.startsWith("/api/reports")
                || path.startsWith("/api/billing/dunning")
                || path.startsWith("/api/billing/cod/remittances")) {
            return false;
        }
        if (path.startsWith("/api/billing/cod/handover")) {
            return role == Role.DRIVER;
        }
        if (path.startsWith("/api/billing/cod/")) {
            return false;
        }
        if (path.startsWith("/api/invoices") && (
                (method == HttpMethod.POST && path.equals("/api/invoices"))
                || path.endsWith("/issue")
                || path.endsWith("/credit-note")
                || path.endsWith("/pay")
                || path.endsWith("/confirm-payment"))) {
            return false;
        }
        if (path.matches("/api/billing/payments/[^/]+/refund")) {
            return false;
        }
        if (method == HttpMethod.GET && path.matches("/api/billing/payments/shipment/[0-9]+")) {
            return role == Role.CLIENT || role == Role.DRIVER;
        }
        if (path.startsWith("/api/billing/payments")) {
            return role == Role.CLIENT;
        }
        if (path.startsWith("/api/billing") || path.startsWith("/api/invoices")) {
            return role == Role.CLIENT;
        }
        return false;
    }

    private Mono<Void> writeErrorResponse(ServerWebExchange exchange, HttpStatus status, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        GatewayErrorResponse errorBody = GatewayErrorResponse.of(status.value(), status.getReasonPhrase(), message);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(errorBody);
        } catch (JsonProcessingException ex) {
            bytes = ("{\"status\":" + status.value() + ",\"message\":\"" + message + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }
}
