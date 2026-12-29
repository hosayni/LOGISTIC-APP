package com.smartlogistics.client.mapper;

import com.smartlogistics.client.dto.AuthenticatedUserResponse;
import com.smartlogistics.client.dto.UserResponse;
import com.smartlogistics.client.entity.UserAccount;
import org.springframework.stereotype.Component;

@Component
public class UserAccountMapper {

    public UserResponse toResponse(UserAccount user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }

    public AuthenticatedUserResponse toAuthenticatedResponse(UserAccount user) {
        return new AuthenticatedUserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole()
        );
    }
}
