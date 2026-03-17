package com.company.mcpgateway.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tool_invocation_log")
public class ToolInvocationLog {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_audit_id", nullable = false)
    private ChatAuditLog chatAuditLog;

    @Column(name = "tool_name")
    private String toolName;

    @Column(name = "tool_source")
    @Enumerated(EnumType.STRING)
    private ToolSource toolSource;

    @Column(name = "mcp_server_id")
    private UUID mcpServerId;

    @Column(name = "input_args")
    private String inputArgs;

    @Column(name = "output_result")
    private String outputResult;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "created_at")
    private Instant createdAt;

    public enum ToolSource { BUILT_IN, MCP_SERVER }
    public enum Status { SUCCESS, ERROR, TIMEOUT }

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public ChatAuditLog getChatAuditLog() {
        return chatAuditLog;
    }

    public void setChatAuditLog(ChatAuditLog chatAuditLog) {
        this.chatAuditLog = chatAuditLog;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public ToolSource getToolSource() {
        return toolSource;
    }

    public void setToolSource(ToolSource toolSource) {
        this.toolSource = toolSource;
    }

    public UUID getMcpServerId() {
        return mcpServerId;
    }

    public void setMcpServerId(UUID mcpServerId) {
        this.mcpServerId = mcpServerId;
    }

    public String getInputArgs() {
        return inputArgs;
    }

    public void setInputArgs(String inputArgs) {
        this.inputArgs = inputArgs;
    }

    public String getOutputResult() {
        return outputResult;
    }

    public void setOutputResult(String outputResult) {
        this.outputResult = outputResult;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Long durationMs) {
        this.durationMs = durationMs;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
