package com.smartlogistics.client.service;

import com.smartlogistics.client.dto.AuthenticateRequest;
import com.smartlogistics.client.dto.AuthenticatedUserResponse;
import com.smartlogistics.client.dto.UserCreateRequest;
import com.smartlogistics.client.dto.UserResponse;
import com.smartlogistics.client.dto.UserUpdateRequest;
import com.smartlogistics.client.entity.Client;
import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import com.smartlogistics.client.exception.AuthenticationFailedException;
import com.smartlogistics.client.exception.BusinessRuleException;
import com.smartlogistics.client.exception.DuplicateResourceException;
import com.smartlogistics.client.mapper.UserAccountMapper;
import com.smartlogistics.client.repository.ClientRepository;
import com.smartlogistics.client.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAccountServiceImplTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private ClientRepository clientRepository;

    private PasswordEncoder passwordEncoder;
    private UserAccountServiceImpl userAccountService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userAccountService = new UserAccountServiceImpl(
                userAccountRepository,
                clientRepository,
                passwordEncoder,
                new UserAccountMapper()
        );
    }

    @Test
    void authenticateShouldSucceedForValidActiveUser() {
        UserAccount user = sampleUser(1L, "admin@smartlogistics.com", "admin123", Role.ADMIN, true);
        when(userAccountRepository.findByEmailIgnoreCase("admin@smartlogistics.com"))
                .thenReturn(Optional.of(user));

        AuthenticatedUserResponse response = userAccountService.authenticate(
                new AuthenticateRequest("ADMIN@smartlogistics.com", "admin123")
        );

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.email()).isEqualTo("admin@smartlogistics.com");
        assertThat(response.role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void authenticateShouldFailForWrongPassword() {
        UserAccount user = sampleUser(1L, "admin@smartlogistics.com", "admin123", Role.ADMIN, true);
        when(userAccountRepository.findByEmailIgnoreCase("admin@smartlogistics.com"))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userAccountService.authenticate(
                new AuthenticateRequest("admin@smartlogistics.com", "wrongpass")
        )).isInstanceOf(AuthenticationFailedException.class);
    }

    @Test
    void authenticateShouldFailForInactiveUser() {
        UserAccount user = sampleUser(2L, "inactive@smartlogistics.com", "secret123", Role.CLIENT, false);
        when(userAccountRepository.findByEmailIgnoreCase("inactive@smartlogistics.com"))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userAccountService.authenticate(
                new AuthenticateRequest("inactive@smartlogistics.com", "secret123")
        )).isInstanceOf(AuthenticationFailedException.class);
    }

    @Test
    void createUserShouldEncodePasswordAndNormalizeEmail() {
        UserCreateRequest request = new UserCreateRequest(
                "Driver One",
                "Driver.One@Smart.ma",
                "driver123",
                Role.DRIVER
        );
        when(userAccountRepository.existsByEmailIgnoreCase("driver.one@smart.ma")).thenReturn(false);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(inv -> {
            UserAccount saved = inv.getArgument(0);
            saved.setId(10L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });

        UserResponse response = userAccountService.createUser(request);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.email()).isEqualTo("driver.one@smart.ma");
        assertThat(response.role()).isEqualTo(Role.DRIVER);
        assertThat(response.active()).isTrue();
        verify(clientRepository, never()).save(any(Client.class));
    }

    @Test
    void createClientUserShouldAutoProvisionLinkedClientProfile() {
        UserCreateRequest request = new UserCreateRequest(
                "New Client",
                "New.Client@Smart.ma",
                "secret123",
                Role.CLIENT
        );
        when(userAccountRepository.existsByEmailIgnoreCase("new.client@smart.ma")).thenReturn(false);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(inv -> {
            UserAccount saved = inv.getArgument(0);
            saved.setId(25L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });
        when(clientRepository.findByEmailIgnoreCase("new.client@smart.ma")).thenReturn(Optional.empty());

        userAccountService.createUser(request);

        verify(clientRepository).save(any(Client.class));
    }

    @Test
    void createClientUserShouldLinkExistingUnlinkedActiveClient() {
        UserCreateRequest request = new UserCreateRequest(
                "Existing Client",
                "existing@smart.ma",
                "secret123",
                Role.CLIENT
        );
        Client existing = Client.builder().id(7L).email("existing@smart.ma").active(true).userId(null).build();
        when(userAccountRepository.existsByEmailIgnoreCase("existing@smart.ma")).thenReturn(false);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(inv -> {
            UserAccount saved = inv.getArgument(0);
            saved.setId(30L);
            saved.setCreatedAt(LocalDateTime.now());
            return saved;
        });
        when(clientRepository.findByEmailIgnoreCase("existing@smart.ma")).thenReturn(Optional.of(existing));

        userAccountService.createUser(request);

        assertThat(existing.getUserId()).isEqualTo(30L);
        verify(clientRepository).save(existing);
    }

    @Test
    void createUserShouldRejectDuplicateEmail() {
        UserCreateRequest request = new UserCreateRequest(
                "Dup User",
                "dup@smart.ma",
                "secret123",
                Role.CLIENT
        );
        when(userAccountRepository.existsByEmailIgnoreCase("dup@smart.ma")).thenReturn(true);

        assertThatThrownBy(() -> userAccountService.createUser(request))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void updateUserShouldKeepPasswordWhenBlankAndUpdateWhenProvided() {
        UserAccount existing = sampleUser(3L, "old@smart.ma", "oldpass123", Role.CLIENT, true);
        String originalHash = existing.getPasswordHash();
        when(userAccountRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(userAccountRepository.existsByEmailIgnoreCaseAndIdNot("new@smart.ma", 3L)).thenReturn(false);
        when(userAccountRepository.save(existing)).thenReturn(existing);

        userAccountService.updateUser(3L, new UserUpdateRequest("New Name", "new@smart.ma", Role.DRIVER, "   "));
        assertThat(existing.getPasswordHash()).isEqualTo(originalHash);
        assertThat(existing.getRole()).isEqualTo(Role.DRIVER);

        userAccountService.updateUser(3L, new UserUpdateRequest("New Name", "new@smart.ma", Role.DRIVER, "newpass123"));
        assertThat(passwordEncoder.matches("newpass123", existing.getPasswordHash())).isTrue();
    }

    @Test
    void updateUserShouldRejectShortOptionalPassword() {
        UserAccount existing = sampleUser(3L, "user@smart.ma", "oldpass123", Role.CLIENT, true);
        when(userAccountRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(userAccountRepository.existsByEmailIgnoreCaseAndIdNot("user@smart.ma", 3L)).thenReturn(false);

        assertThatThrownBy(() -> userAccountService.updateUser(
                3L,
                new UserUpdateRequest("User", "user@smart.ma", Role.CLIENT, "123")
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateUserStatusShouldPreventAdminSelfDeactivation() {
        UserAccount admin = sampleUser(1L, "admin@smartlogistics.com", "admin123", Role.ADMIN, true);
        when(userAccountRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userAccountService.updateUserStatus(1L, false, "ADMIN@smartlogistics.com"))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(admin.isActive()).isTrue();
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void getUsersShouldApplyRoleAndActiveFilters() {
        UserAccount driver = sampleUser(4L, "driver@smartlogistics.com", "driver123", Role.DRIVER, true);
        when(userAccountRepository.findByRoleAndActiveOrderByCreatedAtDesc(Role.DRIVER, true))
                .thenReturn(List.of(driver));

        List<UserResponse> result = userAccountService.getUsers(Role.DRIVER, true);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).role()).isEqualTo(Role.DRIVER);
    }

    private UserAccount sampleUser(Long id, String email, String rawPassword, Role role, boolean active) {
        return UserAccount.builder()
                .id(id)
                .fullName("Sample User")
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .active(active)
                .createdAt(LocalDateTime.now())
                .build();
    }
}
