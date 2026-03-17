package com.company.mcpgateway.dto;

public record ChatEvent(
    String type,
    String content,
    String tool,
    String args
) {
    public static ChatEvent text(String content) { return new ChatEvent("text", content, null, null); }
    public static ChatEvent toolCall(String tool, String args) { return new ChatEvent("tool_call", null, tool, args); }
    public static ChatEvent error(String content) { return new ChatEvent("error", content, null, null); }
    public static ChatEvent done() { return new ChatEvent("done", null, null, null); }
}
