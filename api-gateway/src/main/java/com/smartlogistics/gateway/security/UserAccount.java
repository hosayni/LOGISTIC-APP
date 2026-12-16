package com.smartlogistics.gateway.security;

public record UserAccount(
        String id,
        String fullName,
        String email,
        String passwordHash,
        Role role
) {
}
