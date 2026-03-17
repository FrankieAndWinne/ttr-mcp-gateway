package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.BuiltInToolConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface BuiltInToolConfigRepository extends JpaRepository<BuiltInToolConfig, UUID> {
    Optional<BuiltInToolConfig> findByToolName(String toolName);
}
