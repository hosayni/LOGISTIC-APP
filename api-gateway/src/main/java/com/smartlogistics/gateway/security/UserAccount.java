package com.smartlogistics.gateway.security;

public record UserAccount(
        Long id,
        String fullName,
        String email,
        Role role
) {
}
