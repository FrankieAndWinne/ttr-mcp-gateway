package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.ToolInvocationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ToolInvocationLogRepository extends JpaRepository<ToolInvocationLog, UUID> {
    List<ToolInvocationLog> findByChatAuditLogId(UUID chatAuditId);
}
