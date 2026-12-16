package com.smartlogistics.gateway.dto;

import com.smartlogistics.gateway.security.Role;

public record AuthResponse(
        String token,
        String email,
        String fullName,
        Role role
) {
}
