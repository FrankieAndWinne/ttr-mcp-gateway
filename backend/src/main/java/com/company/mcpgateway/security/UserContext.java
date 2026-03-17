package com.company.mcpgateway.security;

import java.util.List;

public record UserContext(
    String userId,
    String email,
    String name,
    List<String> groups
) {}
