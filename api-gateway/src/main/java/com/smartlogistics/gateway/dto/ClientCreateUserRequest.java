package com.smartlogistics.gateway.dto;

import com.smartlogistics.gateway.security.Role;

public record ClientCreateUserRequest(
        String fullName,
        String email,
        String password,
        Role role
) {
}
