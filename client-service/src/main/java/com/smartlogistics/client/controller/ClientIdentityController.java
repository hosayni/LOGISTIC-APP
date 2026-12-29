package com.smartlogistics.client.controller;

import com.smartlogistics.client.repository.ClientRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ClientIdentityController {
    private final ClientRepository clients;
    public ClientIdentityController(ClientRepository clients) { this.clients = clients; }

    @GetMapping("/api/clients/internal/user/{userId}")
    public ResponseEntity<Long> resolve(@PathVariable Long userId) {
        return ResponseEntity.of(clients.findByUserIdAndActiveTrue(userId).map(c -> c.getId()));
    }
}
