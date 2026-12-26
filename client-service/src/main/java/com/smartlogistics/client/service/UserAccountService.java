package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AuthenticateRequest;
import com.smartlogistics.client.dto.AuthenticatedUserResponse;
import com.smartlogistics.client.dto.UserCreateRequest;
import com.smartlogistics.client.dto.UserResponse;
import com.smartlogistics.client.dto.UserUpdateRequest;
import com.smartlogistics.client.entity.Role;

import java.util.List;

public interface UserAccountService {

    AuthenticatedUserResponse authenticate(AuthenticateRequest request);

    List<UserResponse> getUsers(Role role, Boolean active);

    UserResponse getUserById(Long id);

    UserResponse createUser(UserCreateRequest request);

    UserResponse updateUser(Long id, UserUpdateRequest request);

    UserResponse updateUserStatus(Long id, boolean active, String actorEmail);
}
