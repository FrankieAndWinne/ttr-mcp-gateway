package com.company.mcpgateway.service;

import com.company.mcpgateway.dto.ChatEvent;
import com.company.mcpgateway.dto.ChatRequest;
import com.company.mcpgateway.security.UserContext;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ChatService {

    private final ChatClient chatClient;
    private final McpClientManager mcpClientManager;
    private final AuditService auditService;
    private final ToolCallback[] builtInTools;
    private final ConcurrentHashMap<String, ChatMemory> sessions = new ConcurrentHashMap<>();

    public ChatService(ChatClient chatClient,
                       McpClientManager mcpClientManager,
                       AuditService auditService,
                       @Autowired(required = false) ToolCallback[] builtInTools) {
        this.chatClient = chatClient;
        this.mcpClientManager = mcpClientManager;
        this.auditService = auditService;
        this.builtInTools = builtInTools != null ? builtInTools : new ToolCallback[0];
    }

    public Flux<ChatEvent> chat(ChatRequest request, UserContext user) {
        var audit = auditService.startChat(user, request.sessionId(), request.message());
        var memory = sessions.computeIfAbsent(request.sessionId(),
            k -> MessageWindowChatMemory.builder().maxMessages(20).build());

        ToolCallback[] mcpTools = mcpClientManager.getAllToolCallbacks();
        ToolCallback[] allTools = mergeTools(builtInTools, mcpTools);

        var responseBuilder = new StringBuilder();

        return chatClient.prompt()
            .user(request.message())
            .advisors(a -> a
                .param(ChatMemory.CONVERSATION_ID, request.sessionId())
                .advisors(MessageChatMemoryAdvisor.builder(memory).build()))
            .toolCallbacks(allTools)
            .stream()
            .chatResponse()
            .map(response -> {
                var result = response.getResult();
                if (result != null && result.getOutput() != null) {
                    String content = result.getOutput().getText();
                    if (content != null) {
                        responseBuilder.append(content);
                        return ChatEvent.text(content);
                    }
                }
                return null;
            })
            .filter(event -> event != null)
            .concatWith(Flux.defer(() -> {
                auditService.completeChat(audit.getId(), responseBuilder.toString());
                return Flux.just(ChatEvent.done());
            }))
            .onErrorResume(e -> Flux.just(
                ChatEvent.error("An error occurred: " + e.getMessage()),
                ChatEvent.done()
            ));
    }

    public void clearSession(String sessionId) {
        sessions.remove(sessionId);
    }

    private ToolCallback[] mergeTools(ToolCallback[]... arrays) {
        return Arrays.stream(arrays)
            .flatMap(Arrays::stream)
            .toArray(ToolCallback[]::new);
    }
}
