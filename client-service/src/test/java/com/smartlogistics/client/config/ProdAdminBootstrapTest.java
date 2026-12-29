package com.smartlogistics.client.config;

import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import com.smartlogistics.client.repository.UserAccountRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProdAdminBootstrapTest {

    @Test
    void shouldSkipCreationWhenAdminAlreadyExists() {
        UserAccountRepository repo = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(repo.findByRoleOrderByCreatedAtDesc(Role.ADMIN))
                .thenReturn(List.of(UserAccount.builder().id(1L).role(Role.ADMIN).email("a@b.ma").build()));

        new ProdAdminBootstrap(repo, encoder, "", "", "Admin").run();

        verify(repo, never()).save(any());
        verifyNoInteractions(encoder);
    }

    @Test
    void shouldFailWhenNoAdminAndEnvVarsMissing() {
        UserAccountRepository repo = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(repo.findByRoleOrderByCreatedAtDesc(Role.ADMIN)).thenReturn(List.of());

        assertThatThrownBy(() -> new ProdAdminBootstrap(repo, encoder, "", "", "Admin").run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_EMAIL");
    }

    @Test
    void shouldCreateAdminFromEnvVarsWhenDatabaseHasNoAdmin() {
        UserAccountRepository repo = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(repo.findByRoleOrderByCreatedAtDesc(Role.ADMIN)).thenReturn(List.of());
        when(repo.existsByEmailIgnoreCase("boss@smartlogistics.ma")).thenReturn(false);
        when(encoder.encode("StrongPass#2026")).thenReturn("$2a$hash");
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        new ProdAdminBootstrap(repo, encoder, " Boss@SmartLogistics.ma ", "StrongPass#2026", "Directeur").run();

        ArgumentCaptor<UserAccount> captor = ArgumentCaptor.forClass(UserAccount.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("boss@smartlogistics.ma");
        assertThat(captor.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$hash");
        assertThat(captor.getValue().isActive()).isTrue();
    }
}
