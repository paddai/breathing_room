package com.breathingroom.backend.repository;

import com.breathingroom.backend.model.SecurityEvent;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SecurityEventRepository extends JpaRepository<SecurityEvent, Long> {

    List<SecurityEvent> findByTypeInOrderByCreatedAtDesc(Collection<String> types, Pageable page);

    List<SecurityEvent> findByTypeOrderByCreatedAtDesc(String type, Pageable page);

    long countByTypeAndCreatedAtAfter(String type, LocalDateTime time);

    long countByCreatedAtAfter(LocalDateTime time);

    long deleteByCreatedAtBefore(LocalDateTime time);
}
