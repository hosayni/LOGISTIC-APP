package com.smartlogistics.gateway.dto;

import com.smartlogistics.gateway.security.Role;

public record ClientAuthUserResponse(
        Long id,
        String email,
        String fullName,
        Role role
) {
}
