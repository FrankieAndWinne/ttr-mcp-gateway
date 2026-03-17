package com.company.mcpgateway.controller;

import com.company.mcpgateway.dto.AuditLogDto;
import com.company.mcpgateway.dto.McpServerDto;
import com.company.mcpgateway.model.*;
import com.company.mcpgateway.repository.*;
import com.company.mcpgateway.security.UserContext;
import com.company.mcpgateway.service.AuditService;
import com.company.mcpgateway.service.McpClientManager;
import com.company.mcpgateway.service.McpRegistryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final McpRegistryService registryService;
    private final McpClientManager clientManager;
    private final AllowedGroupRepository groupRepo;
    private final BuiltInToolConfigRepository toolConfigRepo;
    private final AuditService auditService;

    public AdminController(McpRegistryService registryService,
                           McpClientManager clientManager,
                           AllowedGroupRepository groupRepo,
                           BuiltInToolConfigRepository toolConfigRepo,
                           AuditService auditService) {
        this.registryService = registryService;
        this.clientManager = clientManager;
        this.groupRepo = groupRepo;
        this.toolConfigRepo = toolConfigRepo;
        this.auditService = auditService;
    }

    // --- MCP Servers ---

    @GetMapping("/mcp-servers")
    public List<McpServerRegistration> listServers() {
        return registryService.listAll();
    }

    @PostMapping("/mcp-servers")
    public McpServerRegistration registerServer(@Valid @RequestBody McpServerDto dto,
                                                 HttpServletRequest request) {
        var user = (UserContext) request.getAttribute("userContext");
        return registryService.register(dto, user != null ? user.email() : "system");
    }

    @DeleteMapping("/mcp-servers/{id}")
    public void removeServer(@PathVariable UUID id) {
        registryService.remove(id);
    }

    @PostMapping("/mcp-servers/{id}/test")
    public Map<String, Object> testServer(@PathVariable UUID id) {
        boolean ok = registryService.testConnection(id);
        return Map.of("healthy", ok);
    }

    @PostMapping("/mcp-servers/{id}/refresh")
    public Map<String, Object> refreshServer(@PathVariable UUID id) {
        registryService.refresh(id);
        var tools = clientManager.getServerTools(id);
        return Map.of("tools", tools.stream().map(t -> t.name()).toList());
    }

    // --- Allowed Groups ---

    @GetMapping("/allowed-groups")
    public List<AllowedGroup> listGroups() {
        return groupRepo.findAll();
    }

    @PostMapping("/allowed-groups")
    public AllowedGroup addGroup(@RequestBody AllowedGroup group) {
        return groupRepo.save(group);
    }

    @DeleteMapping("/allowed-groups/{id}")
    public void removeGroup(@PathVariable UUID id) {
        groupRepo.deleteById(id);
    }

    // --- Built-in Tools ---

    @GetMapping("/tools")
    public List<BuiltInToolConfig> listToolConfigs() {
        return toolConfigRepo.findAll();
    }

    @PutMapping("/tools/{id}")
    public BuiltInToolConfig updateToolConfig(@PathVariable UUID id,
                                               @RequestBody BuiltInToolConfig config) {
        config.setId(id);
        return toolConfigRepo.save(config);
    }

    // --- Audit Logs ---

    @GetMapping("/audit-logs")
    public Page<ChatAuditLog> queryAuditLogs(
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            Pageable pageable) {
        return auditService.queryLogs(userId, from, to, pageable);
    }

    @GetMapping("/audit-logs/{id}")
    public ResponseEntity<AuditLogDto> getAuditDetail(@PathVariable UUID id) {
        return auditService.getAuditDetail(id)
            .map(log -> ResponseEntity.ok(toDto(log)))
            .orElse(ResponseEntity.notFound().build());
    }

    private AuditLogDto toDto(ChatAuditLog log) {
        var tools = log.getToolInvocations().stream()
            .map(t -> new AuditLogDto.ToolInvocationDto(
                t.getId(), t.getToolName(), t.getToolSource().name(),
                t.getMcpServerId(), t.getInputArgs(), t.getOutputResult(),
                t.getStatus().name(), t.getDurationMs(), t.getCreatedAt()))
            .toList();
        return new AuditLogDto(log.getId(), log.getSessionId(), log.getUserId(),
            log.getUserEmail(), log.getUserName(), log.getUserMessage(),
            log.getAiResponse(), log.getCreatedAt(), tools);
    }
}
