package com.smartlogistics.gateway.controller;

import com.smartlogistics.gateway.dto.AuthResponse;
import com.smartlogistics.gateway.dto.ClientAuthUserResponse;
import com.smartlogistics.gateway.dto.ClientCreateUserRequest;
import com.smartlogistics.gateway.dto.ClientUserStatusResponse;
import com.smartlogistics.gateway.dto.GatewayErrorResponse;
import com.smartlogistics.gateway.dto.LoginRequest;
import com.smartlogistics.gateway.dto.LogoutRequest;
import com.smartlogistics.gateway.dto.RefreshTokenRequest;
import com.smartlogistics.gateway.dto.RegisterRequest;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
import com.smartlogistics.gateway.security.TokenSessionService;
import com.smartlogistics.gateway.security.UserAccount;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String CLIENT_SERVICE_URL = "http://client-service";

    private final WebClient webClient;
    private final JwtService jwtService;
    private final TokenSessionService tokenSessionService;

    public AuthController(
            WebClient.Builder webClientBuilder,
            JwtService jwtService,
            TokenSessionService tokenSessionService
    ) {
        this.webClient = webClientBuilder.baseUrl(CLIENT_SERVICE_URL).build();
        this.jwtService = jwtService;
        this.tokenSessionService = tokenSessionService;
    }

    @PostMapping("/register")
    public Mono<ResponseEntity<Object>> register(@Valid @RequestBody RegisterRequest request) {
        ClientCreateUserRequest createRequest = new ClientCreateUserRequest(
                request.fullName(),
                request.email(),
                request.password(),
                Role.CLIENT
        );

        return webClient.post()
                .uri("/api/users")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(createRequest)
                .retrieve()
                .bodyToMono(ClientAuthUserResponse.class)
                .flatMap(created -> issueTokenPair(
                        new UserAccount(created.id(), created.fullName(), created.email(), created.role()),
                        HttpStatus.CREATED
                ))
                .onErrorResume(WebClientResponseException.Conflict.class, ex ->
                        Mono.just(ResponseEntity.status(HttpStatus.CONFLICT)
                                .body(GatewayErrorResponse.of(
                                        HttpStatus.CONFLICT.value(),
                                        "Conflict",
                                        "Un compte existe déjà avec l'email : " + request.email()
                                ))))
                .onErrorResume(WebClientResponseException.BadRequest.class, ex ->
                        Mono.just(ResponseEntity.status(HttpStatus.BAD_REQUEST)
                                .body(GatewayErrorResponse.of(
                                        HttpStatus.BAD_REQUEST.value(),
                                        "Bad Request",
                                        "Données d'inscription invalides"
                                ))))
                .onErrorResume(ex -> {
                    log.error("Erreur lors de l'inscription via client-service : {}", ex.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                            .body(GatewayErrorResponse.of(
                                    HttpStatus.SERVICE_UNAVAILABLE.value(),
                                    "Service Unavailable",
                                    "Service d'authentification temporairement indisponible"
                            )));
                });
    }

    @PostMapping("/login")
    public Mono<ResponseEntity<Object>> login(@Valid @RequestBody LoginRequest request) {
        return webClient.post()
                .uri("/api/users/authenticate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(ClientAuthUserResponse.class)
                .flatMap(authUser -> issueTokenPair(
                        new UserAccount(authUser.id(), authUser.fullName(), authUser.email(), authUser.role()),
                        HttpStatus.OK
                ))
                .onErrorResume(WebClientResponseException.Unauthorized.class, ex ->
                        Mono.just(unauthorized("Email ou mot de passe incorrect, ou compte désactivé")))
                .onErrorResume(ex -> {
                    log.error("Erreur lors de la connexion via client-service : {}", ex.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                            .body(GatewayErrorResponse.of(
                                    HttpStatus.SERVICE_UNAVAILABLE.value(),
                                    "Service Unavailable",
                                    "Service d'authentification temporairement indisponible"
                            )));
                });
    }

    @PostMapping("/refresh")
    public Mono<ResponseEntity<Object>> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        String presentedRefresh = request.refreshToken();
        if (!jwtService.isRefreshTokenValid(presentedRefresh)) {
            return Mono.just(unauthorized("Refresh token invalide ou expiré"));
        }

        String oldJti = jwtService.extractJti(presentedRefresh);
        String familyId = jwtService.extractFamilyId(presentedRefresh);
        Long userId = jwtService.extractUserId(presentedRefresh);
        String email = jwtService.extractEmail(presentedRefresh);
        String fullName = jwtService.extractFullName(presentedRefresh);
        String roleName = jwtService.extractRole(presentedRefresh);

        if (userId == null) {
            return Mono.just(unauthorized("Refresh token invalide (identifiant manquant)"));
        }

        Duration remainingTtl = jwtService.extractRemainingTtl(presentedRefresh);

        return webClient.get()
                .uri("/api/users/{id}", userId)
                .retrieve()
                .bodyToMono(ClientUserStatusResponse.class)
                .flatMap(remoteUser -> {
                    if (remoteUser == null || !Boolean.TRUE.equals(remoteUser.active())) {
                        return tokenSessionService.revokeRefreshSession(oldJti, familyId, remainingTtl)
                                .thenReturn(unauthorized("Compte désactivé ou introuvable"));
                    }
                    Role effectiveRole = remoteUser.role();
                    if (effectiveRole == null) {
                        return tokenSessionService.revokeRefreshSession(oldJti, familyId, remainingTtl)
                                .thenReturn(unauthorized("Rôle utilisateur invalide"));
                    }
                    String effectiveEmail = remoteUser.email() != null ? remoteUser.email() : email;
                    String effectiveName = remoteUser.fullName() != null
                            ? remoteUser.fullName()
                            : (fullName != null ? fullName : effectiveEmail);

                    UserAccount user = new UserAccount(userId, effectiveName, effectiveEmail, effectiveRole);
                    String newAccessToken = jwtService.generateToken(user);
                    String newRefreshToken = jwtService.generateRefreshToken(user, familyId);
                    String newRefreshJti = jwtService.extractJti(newRefreshToken);
                    Duration refreshTtl = Duration.ofMillis(jwtService.getRefreshExpirationMs());

                    return tokenSessionService.rotateRefreshToken(oldJti, familyId, newRefreshJti, user.email(), refreshTtl)
                            .map(result -> switch (result) {
                                case ROTATED -> ResponseEntity.ok()
                                        .<Object>body(new AuthResponse(
                                                newAccessToken,
                                                newRefreshToken,
                                                jwtService.getExpirationMs() / 1000L,
                                                user.id(),
                                                user.email(),
                                                user.fullName(),
                                                user.role()
                                        ));
                                case REUSE_DETECTED -> unauthorized(
                                        "Réutilisation d'un refresh token révoqué détectée : session invalidée"
                                );
                                case INVALID_OR_REVOKED -> unauthorized("Refresh token invalide ou révoqué");
                            });
                })
                .onErrorResume(WebClientResponseException.NotFound.class, ex ->
                        tokenSessionService.revokeRefreshSession(oldJti, familyId, remainingTtl)
                                .thenReturn(unauthorized("Compte désactivé ou introuvable")))
                .onErrorResume(ex -> {
                    log.error("Erreur lors de la vérification du compte #{} via client-service : {}", userId, ex.getMessage());
                    return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                            .body(GatewayErrorResponse.of(
                                    HttpStatus.SERVICE_UNAVAILABLE.value(),
                                    "Service Unavailable",
                                    "Service d'authentification temporairement indisponible"
                            )));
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
    public Mono<ResponseEntity<Object>> currentUser(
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
                    Long userId = jwtService.extractUserId(token);
                    String email = jwtService.extractEmail(token);
                    String fullName = jwtService.extractFullName(token);
                    String roleName = jwtService.extractRole(token);

                    Role role;
                    try {
                        role = Role.valueOf(roleName);
                    } catch (IllegalArgumentException | NullPointerException ex) {
                        return unauthorized("Rôle JWT invalide");
                    }

                    return ResponseEntity.ok()
                            .<Object>body(new AuthResponse(
                                    token,
                                    null,
                                    jwtService.getExpirationMs() / 1000L,
                                    userId,
                                    email,
                                    fullName != null ? fullName : email,
                                    role
                            ));
                });
    }

    private Mono<ResponseEntity<Object>> issueTokenPair(UserAccount user, HttpStatus status) {
        String familyId = UUID.randomUUID().toString();
        String accessToken = jwtService.generateToken(user);
        String refreshToken = jwtService.generateRefreshToken(user, familyId);
        String refreshJti = jwtService.extractJti(refreshToken);
        Duration refreshTtl = Duration.ofMillis(jwtService.getRefreshExpirationMs());

        return tokenSessionService.storeRefreshToken(refreshJti, familyId, user.email(), refreshTtl)
                .thenReturn(ResponseEntity.status(status)
                        .<Object>body(new AuthResponse(
                                accessToken,
                                refreshToken,
                                jwtService.getExpirationMs() / 1000L,
                                user.id(),
                                user.email(),
                                user.fullName(),
                                user.role()
                        )));
    }

    private ResponseEntity<Object> unauthorized(String message) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(GatewayErrorResponse.of(HttpStatus.UNAUTHORIZED.value(), "Unauthorized", message));
    }
}
