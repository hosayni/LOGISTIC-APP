package com.smartlogistics.gateway.dto;

import com.smartlogistics.gateway.security.Role;

public record AuthResponse(
        String token,
        String refreshToken,
        long expiresIn,
        Long userId,
        String email,
        String fullName,
        Role role
) {
    public AuthResponse(String token, Long userId, String email, String fullName, Role role) {
        this(token, null, 0L, userId, email, fullName, role);
    }
}
