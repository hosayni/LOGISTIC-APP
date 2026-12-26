package com.smartlogistics.gateway.controller;

import com.smartlogistics.gateway.dto.AuthResponse;
import com.smartlogistics.gateway.dto.GatewayErrorResponse;
import com.smartlogistics.gateway.dto.LoginRequest;
import com.smartlogistics.gateway.dto.LogoutRequest;
import com.smartlogistics.gateway.dto.RefreshTokenRequest;
import com.smartlogistics.gateway.dto.RegisterRequest;
import com.smartlogistics.gateway.security.InMemoryUserStore;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.TokenSessionService;
import com.smartlogistics.gateway.security.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final InMemoryUserStore userStore;
    private final JwtService jwtService;
    private final TokenSessionService tokenSessionService;

    @PostMapping("/register")
    public Mono<ResponseEntity<?>> register(@Valid @RequestBody RegisterRequest request) {
        if (userStore.existsByEmail(request.email())) {
            return Mono.just(ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.CONFLICT.value(),
                            "Conflict",
                            "Un compte existe déjà avec l'email : " + request.email()
                    )));
        }

        Role assignedRole = request.role() != null ? request.role() : Role.CLIENT;
        UserAccount created = userStore.register(
                request.fullName(),
                request.email(),
                request.password(),
                assignedRole
        );
        return issueTokenPair(created, HttpStatus.CREATED);
    }

    @PostMapping("/login")
    public Mono<ResponseEntity<?>> login(@Valid @RequestBody LoginRequest request) {
        UserAccount user = userStore.findByEmail(request.email()).orElse(null);
        if (user == null || !userStore.matchesPassword(request.password(), user.passwordHash())) {
            return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.UNAUTHORIZED.value(),
                            "Unauthorized",
                            "Email ou mot de passe incorrect"
                    )));
        }

        return issueTokenPair(user, HttpStatus.OK);
    }

    @PostMapping("/refresh")
    public Mono<ResponseEntity<?>> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        String presentedRefresh = request.refreshToken();
        if (!jwtService.isRefreshTokenValid(presentedRefresh)) {
            return Mono.just(unauthorized("Refresh token invalide ou expiré"));
        }

        String oldJti = jwtService.extractJti(presentedRefresh);
        String familyId = jwtService.extractFamilyId(presentedRefresh);
        String email = jwtService.extractEmail(presentedRefresh);

        UserAccount user = userStore.findByEmail(email).orElse(null);
        if (user == null) {
            return Mono.just(unauthorized("Utilisateur introuvable"));
        }

        String newAccessToken = jwtService.generateToken(user);
        String newRefreshToken = jwtService.generateRefreshToken(user, familyId);
        String newRefreshJti = jwtService.extractJti(newRefreshToken);
        Duration refreshTtl = Duration.ofMillis(jwtService.getRefreshExpirationMs());

        return tokenSessionService.rotateRefreshToken(oldJti, familyId, newRefreshJti, user.email(), refreshTtl)
                .map(result -> switch (result) {
                    case ROTATED -> ResponseEntity.ok(new AuthResponse(
                            newAccessToken,
                            newRefreshToken,
                            jwtService.getExpirationMs() / 1000L,
                            user.email(),
                            user.fullName(),
                            user.role()
                    ));
                    case REUSE_DETECTED -> unauthorized(
                            "Réutilisation d'un refresh token révoqué détectée : session invalidée"
                    );
                    case INVALID_OR_REVOKED -> unauthorized("Refresh token invalide ou révoqué");
                });
    }

    @PostMapping("/logout")
    public Mono<ResponseEntity<Void>> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @RequestBody(required = false) LogoutRequest request
    ) {
        Mono<Void> blacklistAccess = Mono.empty();
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String accessToken = authHeader.substring(7);
            if (jwtService.isAccessTokenValid(accessToken)) {
                String jti = jwtService.extractJti(accessToken);
                Duration remainingTtl = jwtService.extractRemainingTtl(accessToken);
                blacklistAccess = tokenSessionService.blacklistAccessToken(jti, remainingTtl);
            }
        }

        Mono<Void> revokeRefresh = Mono.empty();
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String refreshToken = request.refreshToken();
            if (jwtService.isRefreshTokenValid(refreshToken)) {
                String jti = jwtService.extractJti(refreshToken);
                String familyId = jwtService.extractFamilyId(refreshToken);
                Duration remainingTtl = jwtService.extractRemainingTtl(refreshToken);
                revokeRefresh = tokenSessionService.revokeRefreshSession(jti, familyId, remainingTtl);
            }
        }

        return blacklistAccess.then(revokeRefresh)
                .thenReturn(ResponseEntity.noContent().build());
    }

    @GetMapping("/me")
    public Mono<ResponseEntity<?>> currentUser(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return Mono.just(unauthorized("Token Bearer manquant"));
        }

        String token = authHeader.substring(7);
        if (!jwtService.isAccessTokenValid(token)) {
            return Mono.just(unauthorized("Token JWT invalide ou expiré"));
        }

        String jti = jwtService.extractJti(token);
        return tokenSessionService.isAccessTokenBlacklisted(jti)
                .map(blacklisted -> {
                    if (Boolean.TRUE.equals(blacklisted)) {
                        return unauthorized("Token JWT révoqué");
                    }
                    String email = jwtService.extractEmail(token);
                    UserAccount user = userStore.findByEmail(email).orElse(null);
                    if (user == null) {
                        return unauthorized("Utilisateur introuvable");
                    }
                    return ResponseEntity.ok(new AuthResponse(
                            token,
                            null,
                            jwtService.getExpirationMs() / 1000L,
                            user.email(),
                            user.fullName(),
                            user.role()
                    ));
                });
    }

    private Mono<ResponseEntity<?>> issueTokenPair(UserAccount user, HttpStatus status) {
        String familyId = UUID.randomUUID().toString();
        String accessToken = jwtService.generateToken(user);
        String refreshToken = jwtService.generateRefreshToken(user, familyId);
        String refreshJti = jwtService.extractJti(refreshToken);
        Duration refreshTtl = Duration.ofMillis(jwtService.getRefreshExpirationMs());

        return tokenSessionService.storeRefreshToken(refreshJti, familyId, user.email(), refreshTtl)
                .thenReturn(ResponseEntity.status(status)
                        .body(new AuthResponse(
                                accessToken,
                                refreshToken,
                                jwtService.getExpirationMs() / 1000L,
                                user.email(),
                                user.fullName(),
                                user.role()
                        )));
    }

    private ResponseEntity<GatewayErrorResponse> unauthorized(String message) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(GatewayErrorResponse.of(HttpStatus.UNAUTHORIZED.value(), "Unauthorized", message));
    }
}
