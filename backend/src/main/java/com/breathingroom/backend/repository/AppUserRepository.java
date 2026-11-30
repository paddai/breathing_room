package com.breathingroom.backend.repository;

import com.breathingroom.backend.model.AppUser;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByRole(String role);

    long countByEnabledFalse();

    long countByTwoFactorEnabledTrue();

    long countByCreatedAtAfter(LocalDateTime time);
}
