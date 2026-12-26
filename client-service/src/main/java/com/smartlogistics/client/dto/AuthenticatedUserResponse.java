package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.Role;

public record AuthenticatedUserResponse(
        Long id,
        String email,
        String fullName,
        Role role
) {
}
