package com.company.mcpgateway.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Component
public class JiraTools {

    private final RestClient restClient;

    public JiraTools(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder
            .baseUrl(System.getenv().getOrDefault("JIRA_BASE_URL", "https://jira.company.com"))
            .defaultHeader("Authorization",
                "Basic " + System.getenv().getOrDefault("JIRA_API_TOKEN", ""))
            .build();
    }

    @Tool(description = "Look up a Jira issue by its key (e.g., PROJ-123) and return its summary, status, assignee, and priority")
    public Map<String, Object> getJiraIssue(
            @ToolParam(description = "The Jira issue key, e.g., PROJ-123") String issueKey) {
        var response = restClient.get()
            .uri("/rest/api/2/issue/{key}?fields=summary,status,assignee,priority", issueKey)
            .retrieve()
            .body(Map.class);

        if (response == null) return Map.of("error", "Issue not found");

        var fields = (Map<String, Object>) response.get("fields");
        return Map.of(
            "key", issueKey,
            "summary", fields.getOrDefault("summary", "N/A"),
            "status", extractName(fields.get("status")),
            "assignee", extractName(fields.get("assignee")),
            "priority", extractName(fields.get("priority"))
        );
    }

    @Tool(description = "Search Jira issues using a JQL query and return up to 10 matching issues with key, summary, and status")
    public Map<String, Object> searchJiraIssues(
            @ToolParam(description = "JQL query string, e.g., 'project = PROJ AND status = Open'") String jql) {
        var response = restClient.get()
            .uri("/rest/api/2/search?jql={jql}&maxResults=10&fields=summary,status", jql)
            .retrieve()
            .body(Map.class);

        return response != null ? response : Map.of("issues", List.of());
    }

    private String extractName(Object field) {
        if (field instanceof Map<?, ?> map) {
            return String.valueOf(map.getOrDefault("name",
                map.getOrDefault("displayName", "Unassigned")));
        }
        return "N/A";
    }
}
