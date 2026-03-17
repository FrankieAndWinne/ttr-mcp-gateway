package com.company.mcpgateway.service;

import com.company.mcpgateway.model.ChatAuditLog;
import com.company.mcpgateway.model.ToolInvocationLog;
import com.company.mcpgateway.repository.ChatAuditLogRepository;
import com.company.mcpgateway.repository.ToolInvocationLogRepository;
import com.company.mcpgateway.security.UserContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuditService {

    private final ChatAuditLogRepository chatRepo;
    private final ToolInvocationLogRepository toolRepo;

    public AuditService(ChatAuditLogRepository chatRepo, ToolInvocationLogRepository toolRepo) {
        this.chatRepo = chatRepo;
        this.toolRepo = toolRepo;
    }

    @Transactional
    public ChatAuditLog startChat(UserContext user, String sessionId, String message) {
        var log = new ChatAuditLog();
        log.setSessionId(sessionId);
        log.setUserId(user.userId());
        log.setUserEmail(user.email());
        log.setUserName(user.name());
        log.setUserMessage(message);
        return chatRepo.save(log);
    }

    @Transactional
    public void completeChat(UUID auditId, String aiResponse) {
        chatRepo.findById(auditId).ifPresent(log -> {
            log.setAiResponse(aiResponse);
            chatRepo.save(log);
        });
    }

    @Transactional
    public ToolInvocationLog logToolCall(ChatAuditLog audit, String toolName,
            ToolInvocationLog.ToolSource source, UUID mcpServerId,
            String inputArgs, String outputResult,
            ToolInvocationLog.Status status, long durationMs) {
        var log = new ToolInvocationLog();
        log.setChatAuditLog(audit);
        log.setToolName(toolName);
        log.setToolSource(source);
        log.setMcpServerId(mcpServerId);
        log.setInputArgs(inputArgs);
        log.setOutputResult(outputResult);
        log.setStatus(status);
        log.setDurationMs(durationMs);
        return toolRepo.save(log);
    }

    public Page<ChatAuditLog> queryLogs(String userId, Instant from, Instant to, Pageable pageable) {
        if (userId != null) {
            return chatRepo.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
        if (from != null && to != null) {
            return chatRepo.findByCreatedAtBetweenOrderByCreatedAtDesc(from, to, pageable);
        }
        return chatRepo.findAll(pageable);
    }

    public Optional<ChatAuditLog> getAuditDetail(UUID id) {
        return chatRepo.findById(id);
    }
}
