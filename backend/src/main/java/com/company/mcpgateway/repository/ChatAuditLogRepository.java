package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.ChatAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.UUID;

public interface ChatAuditLogRepository extends JpaRepository<ChatAuditLog, UUID> {
    Page<ChatAuditLog> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);
    Page<ChatAuditLog> findByCreatedAtBetweenOrderByCreatedAtDesc(Instant from, Instant to, Pageable pageable);
}
