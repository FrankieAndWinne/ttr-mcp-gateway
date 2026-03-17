package com.company.mcpgateway.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenAiConfig {

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder) {
        return builder
            .defaultSystem("You are a helpful assistant for the department. "
                + "You have access to various tools including Jira, and MCP servers. "
                + "Use the available tools to answer user questions accurately. "
                + "If a tool call fails, inform the user and suggest alternatives.")
            .build();
    }
}
