package com.company.mcpgateway.config;

import com.company.mcpgateway.tools.JiraTools;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BuiltInToolsConfig {

    @Bean
    public ToolCallback[] builtInTools(JiraTools jiraTools) {
        return MethodToolCallbackProvider.builder()
            .toolObjects(jiraTools)
            .build()
            .getToolCallbacks();
    }
}
