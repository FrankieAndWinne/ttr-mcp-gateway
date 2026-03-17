package com.company.mcpgateway.service;

import com.company.mcpgateway.dto.McpServerDto;
import com.company.mcpgateway.model.McpServerRegistration;
import com.company.mcpgateway.repository.McpServerRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class McpRegistryService {

    private final McpServerRepository repo;
    private final McpClientManager clientManager;

    public McpRegistryService(McpServerRepository repo, McpClientManager clientManager) {
        this.repo = repo;
        this.clientManager = clientManager;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeOnStartup() {
        repo.findByEnabledTrue().forEach(clientManager::registerClient);
    }

    public List<McpServerRegistration> listAll() {
        return repo.findAll();
    }

    @Transactional
    public McpServerRegistration register(McpServerDto dto, String createdBy) {
        var server = new McpServerRegistration();
        server.setName(dto.name());
        server.setDescription(dto.description());
        server.setTransportType(dto.transportType());
        server.setUrl(dto.url());
        server.setHeaders(dto.headers());
        server.setEnabled(dto.enabled());
        server.setSource(McpServerRegistration.Source.DYNAMIC);
        server.setCreatedBy(createdBy);
        server = repo.save(server);
        if (server.isEnabled()) {
            clientManager.registerClient(server);
        }
        return server;
    }

    @Transactional
    public void remove(UUID id) {
        clientManager.removeClient(id);
        repo.deleteById(id);
    }

    public void refresh(UUID id) {
        repo.findById(id).ifPresent(clientManager::refreshClient);
    }

    public boolean testConnection(UUID id) {
        return clientManager.testConnection(id);
    }
}
