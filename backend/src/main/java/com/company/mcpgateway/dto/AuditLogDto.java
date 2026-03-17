package com.company.mcpgateway.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AuditLogDto(
    UUID id,
    String sessionId,
    String userId,
    String userEmail,
    String userName,
    String userMessage,
    String aiResponse,
    Instant createdAt,
    List<ToolInvocationDto> toolInvocations
) {
    public record ToolInvocationDto(
        UUID id,
        String toolName,
        String toolSource,
        UUID mcpServerId,
        String inputArgs,
        String outputResult,
        String status,
        Long durationMs,
        Instant createdAt
    ) {}
}
