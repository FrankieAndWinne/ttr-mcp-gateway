package com.company.mcpgateway.dto;

import com.company.mcpgateway.model.McpServerRegistration.TransportType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record McpServerDto(
    UUID id,
    @NotBlank String name,
    String description,
    @NotNull TransportType transportType,
    @NotBlank String url,
    String headers,
    boolean enabled
) {}
