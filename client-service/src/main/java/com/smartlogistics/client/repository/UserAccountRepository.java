package com.smartlogistics.client.repository;

import com.smartlogistics.client.entity.Role;
import com.smartlogistics.client.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    List<UserAccount> findAllByOrderByCreatedAtDesc();

    List<UserAccount> findByRoleOrderByCreatedAtDesc(Role role);

    List<UserAccount> findByActiveOrderByCreatedAtDesc(boolean active);

    List<UserAccount> findByRoleAndActiveOrderByCreatedAtDesc(Role role, boolean active);
}
