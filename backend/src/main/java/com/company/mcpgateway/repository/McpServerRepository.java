package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.McpServerRegistration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface McpServerRepository extends JpaRepository<McpServerRegistration, UUID> {
    List<McpServerRegistration> findByEnabledTrue();
    List<McpServerRegistration> findBySource(McpServerRegistration.Source source);
}
