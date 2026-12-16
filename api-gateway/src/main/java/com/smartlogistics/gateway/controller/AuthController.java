package com.smartlogistics.gateway.controller;

import com.smartlogistics.gateway.dto.AuthResponse;
import com.smartlogistics.gateway.dto.GatewayErrorResponse;
import com.smartlogistics.gateway.dto.LoginRequest;
import com.smartlogistics.gateway.dto.RegisterRequest;
import com.smartlogistics.gateway.security.InMemoryUserStore;
import com.smartlogistics.gateway.security.JwtService;
import com.smartlogistics.gateway.security.Role;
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

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final InMemoryUserStore userStore;
    private final JwtService jwtService;

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        if (userStore.existsByEmail(request.email())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.CONFLICT.value(),
                            "Conflict",
                            "Un compte existe déjà avec l'email : " + request.email()
                    ));
        }

        Role assignedRole = request.role() != null ? request.role() : Role.CLIENT;
        UserAccount created = userStore.register(
                request.fullName(),
                request.email(),
                request.password(),
                assignedRole
        );
        String token = jwtService.generateToken(created);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new AuthResponse(token, created.email(), created.fullName(), created.role()));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        UserAccount user = userStore.findByEmail(request.email()).orElse(null);
        if (user == null || !userStore.matchesPassword(request.password(), user.passwordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.UNAUTHORIZED.value(),
                            "Unauthorized",
                            "Email ou mot de passe incorrect"
                    ));
        }

        String token = jwtService.generateToken(user);
        return ResponseEntity.ok(new AuthResponse(token, user.email(), user.fullName(), user.role()));
    }

    @GetMapping("/me")
    public ResponseEntity<?> currentUser(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.UNAUTHORIZED.value(),
                            "Unauthorized",
                            "Token Bearer manquant"
                    ));
        }

        String token = authHeader.substring(7);
        if (!jwtService.isTokenValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.UNAUTHORIZED.value(),
                            "Unauthorized",
                            "Token JWT invalide ou expiré"
                    ));
        }

        String email = jwtService.extractEmail(token);
        UserAccount user = userStore.findByEmail(email).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(GatewayErrorResponse.of(
                            HttpStatus.UNAUTHORIZED.value(),
                            "Unauthorized",
                            "Utilisateur introuvable"
                    ));
        }

        return ResponseEntity.ok(new AuthResponse(token, user.email(), user.fullName(), user.role()));
    }
}
