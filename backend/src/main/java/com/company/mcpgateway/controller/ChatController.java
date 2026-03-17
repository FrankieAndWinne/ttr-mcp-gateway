package com.company.mcpgateway.controller;

import com.company.mcpgateway.dto.ChatEvent;
import com.company.mcpgateway.dto.ChatRequest;
import com.company.mcpgateway.security.UserContext;
import com.company.mcpgateway.service.ChatService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ChatEvent> chat(@Valid @RequestBody ChatRequest request,
                                HttpServletRequest httpRequest) {
        var user = (UserContext) httpRequest.getAttribute("userContext");
        return chatService.chat(request, user);
    }

    @DeleteMapping("/session")
    public void clearSession(@RequestParam String sessionId) {
        chatService.clearSession(sessionId);
    }
}
