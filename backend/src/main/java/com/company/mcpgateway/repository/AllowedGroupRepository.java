package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.AllowedGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface AllowedGroupRepository extends JpaRepository<AllowedGroup, UUID> {
    boolean existsByGroupName(String groupName);
}
