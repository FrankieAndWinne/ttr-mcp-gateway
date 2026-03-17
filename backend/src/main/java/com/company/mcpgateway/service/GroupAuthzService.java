package com.company.mcpgateway.service;

import com.company.mcpgateway.repository.AllowedGroupRepository;
import com.company.mcpgateway.model.AllowedGroup;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class GroupAuthzService {

    private final AllowedGroupRepository repo;

    public GroupAuthzService(AllowedGroupRepository repo) {
        this.repo = repo;
    }

    public boolean isAuthorized(List<String> userGroups) {
        if (userGroups == null || userGroups.isEmpty()) return false;
        Set<String> allowed = repo.findAll().stream()
            .map(AllowedGroup::getGroupName)
            .collect(Collectors.toSet());
        if (allowed.isEmpty()) return true; // no groups configured = open access
        return userGroups.stream().anyMatch(allowed::contains);
    }
}
