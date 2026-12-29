package com.smartlogistics.gateway.dto;

import com.smartlogistics.gateway.security.Role;

public record ClientUserStatusResponse(
        Long id,
        String email,
        String fullName,
        Role role,
        Boolean active
) {
}
