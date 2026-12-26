package com.smartlogistics.client.controller;

import com.smartlogistics.client.dto.AuthenticateRequest;
import com.smartlogistics.client.dto.AuthenticatedUserResponse;
import com.smartlogistics.client.dto.UserCreateRequest;
import com.smartlogistics.client.dto.UserResponse;
import com.smartlogistics.client.dto.UserStatusUpdateRequest;
import com.smartlogistics.client.dto.UserUpdateRequest;
import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.service.UserAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "Gestion des comptes utilisateurs et authentification interne")
public class UserAccountController {

    private final UserAccountService userAccountService;

    @PostMapping("/authenticate")
    @Operation(summary = "Authentifier un utilisateur (endpoint interne pour api-gateway)")
    public ResponseEntity<AuthenticatedUserResponse> authenticate(
            @Valid @RequestBody AuthenticateRequest request
    ) {
        return ResponseEntity.ok(userAccountService.authenticate(request));
    }

    @GetMapping
    @Operation(summary = "Lister les comptes utilisateurs avec filtres optionnels")
    public ResponseEntity<List<UserResponse>> getUsers(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active
    ) {
        return ResponseEntity.ok(userAccountService.getUsers(role, active));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un compte utilisateur par identifiant")
    public ResponseEntity<UserResponse> getUserById(@PathVariable Long id) {
        return ResponseEntity.ok(userAccountService.getUserById(id));
    }

    @PostMapping
    @Operation(summary = "Créer un compte utilisateur (ADMIN, CLIENT ou DRIVER)")
    public ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody UserCreateRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail
    ) {
        log.info("Création du compte {} ({}) demandée par {}", request.email(), request.role(), actorEmail);
        return ResponseEntity.status(HttpStatus.CREATED).body(userAccountService.createUser(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un compte utilisateur")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UserUpdateRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail
    ) {
        log.info("Mise à jour du compte #{} demandée par {}", id, actorEmail);
        return ResponseEntity.ok(userAccountService.updateUser(id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Activer ou désactiver un compte utilisateur")
    public ResponseEntity<UserResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UserStatusUpdateRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String actorEmail
    ) {
        log.info("Changement de statut du compte #{} -> active={} par {}", id, request.active(), actorEmail);
        return ResponseEntity.ok(userAccountService.updateUserStatus(id, request.active(), actorEmail));
    }
}
