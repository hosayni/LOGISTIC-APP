package com.smartlogistics.gateway.dto;

import com.smartlogistics.gateway.security.Role;

public record AuthResponse(
        String token,
        String refreshToken,
        long expiresIn,
        String email,
        String fullName,
        Role role
) {
    public AuthResponse(String token, String email, String fullName, Role role) {
        this(token, null, 0L, email, fullName, role);
    }
}
