package com.smartlogistics.client.repository;

import com.smartlogistics.client.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClientRepository extends JpaRepository<Client, Long> {

    List<Client> findByActiveTrue();
    Optional<Client> findByUserIdAndActiveTrue(Long userId);

    Optional<Client> findByIdAndActiveTrue(Long id);

    Optional<Client> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
}
