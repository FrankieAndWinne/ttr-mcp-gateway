package com.company.mcpgateway.dto;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(
    @NotBlank String message,
    @NotBlank String sessionId
) {}
