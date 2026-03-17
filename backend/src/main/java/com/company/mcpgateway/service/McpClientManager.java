package com.company.mcpgateway.service;

import com.company.mcpgateway.model.McpServerRegistration;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

@Service
public class McpClientManager {

    private static final Logger log = LoggerFactory.getLogger(McpClientManager.class);

    private final ConcurrentHashMap<UUID, McpSyncClient> clients = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Boolean> healthStatus = new ConcurrentHashMap<>();

    public void registerClient(McpServerRegistration server) {
        try {
            var transport = createTransport(server);
            var client = McpClient.using(transport).sync();
            client.initialize();
            clients.put(server.getId(), client);
            healthStatus.put(server.getId(), true);
            log.info("Registered MCP client: {} ({})", server.getName(), server.getUrl());
        } catch (Exception e) {
            log.error("Failed to connect to MCP server: {} ({})", server.getName(), server.getUrl(), e);
            healthStatus.put(server.getId(), false);
        }
    }

    public void removeClient(UUID serverId) {
        var client = clients.remove(serverId);
        healthStatus.remove(serverId);
        if (client != null) {
            try { client.close(); } catch (Exception e) {
                log.warn("Error closing MCP client {}", serverId, e);
            }
        }
    }

    public void refreshClient(McpServerRegistration server) {
        removeClient(server.getId());
        registerClient(server);
    }

    public ToolCallback[] getAllToolCallbacks() {
        return clients.entrySet().stream()
            .filter(e -> healthStatus.getOrDefault(e.getKey(), false))
            .flatMap(e -> {
                try {
                    return Stream.of(new SyncMcpToolCallbackProvider(e.getValue()).getToolCallbacks());
                } catch (Exception ex) {
                    log.warn("Failed to get tools from MCP server {}", e.getKey(), ex);
                    healthStatus.put(e.getKey(), false);
                    return Stream.empty();
                }
            })
            .toArray(ToolCallback[]::new);
    }

    public boolean testConnection(UUID serverId) {
        var client = clients.get(serverId);
        if (client == null) return false;
        try {
            client.ping();
            healthStatus.put(serverId, true);
            return true;
        } catch (Exception e) {
            healthStatus.put(serverId, false);
            return false;
        }
    }

    public List<McpSchema.Tool> getServerTools(UUID serverId) {
        var client = clients.get(serverId);
        if (client == null) return List.of();
        return client.listTools().tools();
    }

    public Map<UUID, Boolean> getHealthStatuses() {
        return Collections.unmodifiableMap(healthStatus);
    }

    @PreDestroy
    void shutdown() {
        clients.forEach((id, client) -> {
            try { client.close(); } catch (Exception e) {
                log.warn("Error closing MCP client {} on shutdown", id, e);
            }
        });
        clients.clear();
    }

    private HttpClientSseClientTransport createTransport(McpServerRegistration server) {
        return HttpClientSseClientTransport.builder(server.getUrl()).build();
    }
}
