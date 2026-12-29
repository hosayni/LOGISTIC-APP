package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AuthenticateRequest;
import com.smartlogistics.client.dto.AuthenticatedUserResponse;
import com.smartlogistics.client.dto.UserCreateRequest;
import com.smartlogistics.client.dto.UserResponse;
import com.smartlogistics.client.dto.UserUpdateRequest;
import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import com.smartlogistics.client.exception.AuthenticationFailedException;
import com.smartlogistics.client.exception.BusinessRuleException;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.exception.ResourceNotFoundException;
import com.smartlogistics.client.mapper.UserAccountMapper;
import com.smartlogistics.client.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class UserAccountServiceImpl implements UserAccountService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserAccountMapper userAccountMapper;

    @Override
    @Transactional(readOnly = true)
    public AuthenticatedUserResponse authenticate(AuthenticateRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        UserAccount user = userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AuthenticationFailedException("Email ou mot de passe incorrect"));

        if (!user.isActive()) {
            throw new AuthenticationFailedException("Ce compte utilisateur est désactivé");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AuthenticationFailedException("Email ou mot de passe incorrect");
        }

        return userAccountMapper.toAuthenticatedResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getUsers(Role role, Boolean active) {
        List<UserAccount> users;
        if (role != null && active != null) {
            users = userAccountRepository.findByRoleAndActiveOrderByCreatedAtDesc(role, active);
        } else if (role != null) {
            users = userAccountRepository.findByRoleOrderByCreatedAtDesc(role);
        } else if (active != null) {
            users = userAccountRepository.findByActiveOrderByCreatedAtDesc(active);
        } else {
            users = userAccountRepository.findAllByOrderByCreatedAtDesc();
        }
        return users.stream().map(userAccountMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        return userAccountMapper.toResponse(findOrThrow(id));
    }

    @Override
    public UserResponse createUser(UserCreateRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("Un compte existe déjà avec l'email : " + normalizedEmail);
        }

        UserAccount user = UserAccount.builder()
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(request.role())
                .active(true)
                .build();

        return userAccountMapper.toResponse(userAccountRepository.save(user));
    }

    @Override
    public UserResponse updateUser(Long id, UserUpdateRequest request) {
        UserAccount existing = findOrThrow(id);
        String normalizedEmail = normalizeEmail(request.email());
        if (userAccountRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new DuplicateResourceException("Un autre compte utilise déjà l'email : " + normalizedEmail);
        }

        existing.setFullName(request.fullName().trim());
        existing.setEmail(normalizedEmail);
        existing.setRole(request.role());

        if (request.password() != null && !request.password().isBlank()) {
            String trimmedPassword = request.password().trim();
            if (trimmedPassword.length() < 6) {
                throw new BusinessRuleException("Le mot de passe doit contenir au moins 6 caractères");
            }
            existing.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        return userAccountMapper.toResponse(userAccountRepository.save(existing));
    }

    @Override
    public UserResponse updateUserStatus(Long id, boolean active, String actorEmail) {
        UserAccount existing = findOrThrow(id);
        if (!active && actorEmail != null && actorEmail.trim().equalsIgnoreCase(existing.getEmail())) {
            throw new BusinessRuleException("Un administrateur ne peut pas désactiver son propre compte");
        }
        existing.setActive(active);
        return userAccountMapper.toResponse(userAccountRepository.save(existing));
    }

    private UserAccount findOrThrow(Long id) {
        return userAccountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable avec l'identifiant : " + id));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
