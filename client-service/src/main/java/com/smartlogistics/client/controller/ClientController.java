package com.smartlogistics.client.controller;

import com.smartlogistics.client.dto.AddressRequest;
import com.smartlogistics.client.dto.AddressResponse;
import com.smartlogistics.client.dto.AddressValidationRequest;
import com.smartlogistics.client.dto.AddressValidationResponse;
import com.smartlogistics.client.dto.ClientRequest;
import com.smartlogistics.client.dto.ClientResponse;
import com.smartlogistics.client.service.ClientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/clients")
@RequiredArgsConstructor
@Tag(name = "Clients", description = "Endpoints de gestion des clients et de leurs adresses")
public class ClientController {

    private final ClientService clientService;

    @org.springframework.beans.factory.annotation.Autowired
    private com.smartlogistics.client.repository.ClientRepository profiles;
    @org.springframework.beans.factory.annotation.Autowired
    private com.smartlogistics.client.repository.UserAccountRepository accounts;

    @PutMapping("/{id}/account")
    @org.springframework.transaction.annotation.Transactional
    public void link(@PathVariable Long id, @RequestHeader("X-User-Role") String role) {
        if (!"ADMIN".equals(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var profile = profiles.findByIdAndActiveTrue(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var account = accounts.findByEmailIgnoreCase(profile.getEmail())
                .filter(u -> u.getRole() == com.smartlogistics.client.entity.Role.CLIENT && u.isActive())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Compte client actif introuvable"));
        if (profile.getUserId() != null && !profile.getUserId().equals(account.getId())
                || profiles.findByUserIdAndActiveTrue(account.getId()).filter(p -> !id.equals(p.getId())).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Association déjà existante");
        profile.setUserId(account.getId());
    }

    @PostMapping
    @Operation(summary = "Créer un client")
    public ResponseEntity<ClientResponse> create(
            @Valid @RequestBody ClientRequest body,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        if ("CLIENT".equals(userRole) || "DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        log.info("Création client demandée par {} [{}]", userEmail, userRole);
        return ResponseEntity.status(HttpStatus.CREATED).body(clientService.createClient(body));
    }

    @GetMapping
    @Operation(summary = "Lister les clients actifs")
    public ResponseEntity<List<ClientResponse>> listActive(
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        List<ClientResponse> all = clientService.getAllActiveClients();
        if ("CLIENT".equals(userRole)) {
            if (userEmail == null || userEmail.isBlank()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
            }
            return ResponseEntity.ok(all.stream()
                    .filter(c -> c.email() != null && userEmail.equalsIgnoreCase(c.email()))
                    .toList());
        }
        return ResponseEntity.ok(all);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un client par identifiant")
    public ResponseEntity<ClientResponse> fetchById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        ClientResponse client = clientService.getClientById(id);
        assertClientOwnership(client.email(), userRole, userEmail);
        return ResponseEntity.ok(client);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un client")
    public ResponseEntity<ClientResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody ClientRequest body,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("CLIENT".equals(userRole)) {
            assertClientOwnership(clientService.getClientById(id).email(), userRole, userEmail);
        } else if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action refusée");
        }
        log.info("Mise à jour client #{} par {}", id, userEmail);
        return ResponseEntity.ok(clientService.updateClient(id, body));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Désactiver un client (suppression logique)")
    public ResponseEntity<Void> softDelete(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("CLIENT".equals(userRole) || "DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action réservée à l'administrateur");
        }
        log.info("Suppression logique client #{} par {}", id, userEmail);
        clientService.softDeleteClient(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/addresses")
    @Operation(summary = "Ajouter une adresse au carnet d'un client")
    public ResponseEntity<AddressResponse> addAddress(
            @PathVariable Long id,
            @Valid @RequestBody AddressRequest body,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("CLIENT".equals(userRole)) {
            assertClientOwnership(clientService.getClientById(id).email(), userRole, userEmail);
        } else if ("DRIVER".equals(userRole)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Action refusée");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(clientService.addAddress(id, body));
    }

    @GetMapping("/{id}/addresses")
    @Operation(summary = "Lister les adresses d'un client")
    public ResponseEntity<List<AddressResponse>> getAddresses(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        if ("CLIENT".equals(userRole)) {
            assertClientOwnership(clientService.getClientById(id).email(), userRole, userEmail);
        }
        return ResponseEntity.ok(clientService.getClientAddresses(id));
    }

    private void assertClientOwnership(String ownerEmail, String userRole, String userEmail) {
        if ("CLIENT".equals(userRole) && (userEmail == null || ownerEmail == null || !userEmail.equalsIgnoreCase(ownerEmail))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit aux données d'un autre client");
        }
    }

    @PostMapping("/addresses/validate")
    @Operation(summary = "Valider et normaliser une adresse (statut consultatif VERIFIED/WARNING)")
    public ResponseEntity<AddressValidationResponse> validateAddress(
            @Valid @RequestBody AddressValidationRequest body
    ) {
        return ResponseEntity.ok(clientService.validateAddress(body));
    }
}
