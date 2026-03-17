# MCP Gateway — Design Document

**Date:** 2026-03-16
**Status:** Approved

## 1. Problem Statement

Not all IT and business users are familiar with MCP configuration in VS Code. Setting up `mcp.json`, managing MCP server connections, and understanding the protocol is a barrier to adoption. The department needs a simple, centralized way for all users to access MCP-powered tools through a chatbot interface with proper authentication and audit controls.

## 2. Solution Overview

A department-level **MCP Gateway** that provides:

- A **Streamlit chatbot UI** as the single entry point for all users
- A **Spring Boot backend** that acts as an MCP client, connecting to multiple downstream MCP servers registered by different teams
- **Built-in tools** (e.g., Jira lookup) hosted directly in the gateway for common functionality
- **OAuth2/OIDC authentication** with AD group-based access control
- **Audit trail** of all user interactions and tool invocations
- **Admin UI** for dynamic MCP server registration and management

## 3. Architecture

### 3.1 Approach

**Spring AI MCP Client Gateway** — the Spring Boot backend acts as an MCP client using Spring AI's built-in MCP client support. It connects to downstream MCP servers (via SSE / Streamable HTTP), discovers their tools, and exposes a unified chat API. Spring AI's function-calling mechanism lets the LLM automatically select and invoke the right tools based on user queries.

Built-in tools are implemented as Spring AI `@Tool` annotated methods within the gateway itself. The LLM sees both built-in and MCP-sourced tools as a single flat list and picks whichever best matches the query.

### 3.2 High-Level Diagram

```
┌─────────────────┐         ┌──────────────────────────────────────────────┐
│                  │  REST/  │            Spring Boot Backend               │
│   Streamlit UI   │  SSE   │                                              │
│  (Chatbot +      │◄──────►│  ┌──────────────────────────────────────┐    │
│   Admin Pages)   │        │  │           ChatService                │    │
│                  │        │  │       (Spring AI ChatClient)         │    │
└─────────────────┘        │  │   tools = builtInTools + mcpTools     │    │
                            │  └────────┬──────────────┬──────────────┘    │
                            │           │              │                   │
                            │  ┌────────▼────────┐  ┌──▼───────────────┐   │
                            │  │  Built-in Tools │  │  MCP Client Mgr  │   │
                            │  │  • Jira lookup  │  │  (remote tools)  │   │
                            │  │  • Confluence   │  │                  │   │
                            │  │  • ...          │  │  ┌───┐ ┌───┐     │   │
                            │  └────────────────┘  │  │Srv│ │Srv│ ... │   │
                            │                      │  └───┘ └───┘     │   │
                            │  ┌────────────────┐  └──────────────────┘   │
                            │  │  PostgreSQL     │                        │
                            │  │  (registrations,│                        │
                            │  │   audit, auth)  │                        │
                            │  └────────────────┘                        │
                            └──────────────────────────────────────────────┘
                                       │          │          │
                                 SSE/HTTP    SSE/HTTP    SSE/HTTP
                                       │          │          │
                                 ┌─────▼──┐ ┌─────▼──┐ ┌────▼───┐
                                 │MCP Srv │ │MCP Srv │ │MCP Srv │
                                 │  (IT)  │ │ (Biz)  │ │ (Ops)  │
                                 └────────┘ └────────┘ └────────┘
```

### 3.3 Key Components

| Component | Responsibility |
|---|---|
| **Streamlit UI** | Chatbot interface + admin pages for MCP server management. Communicates with backend via REST and SSE. |
| **ChatController** | Accepts user messages, streams LLM responses as SSE events. |
| **AdminController** | CRUD for MCP server registrations, allowed groups, built-in tools, audit logs. |
| **ChatService** | Orchestrates Spring AI `ChatClient` with all tool callbacks, manages session memory, triggers audit logging. |
| **McpRegistryService** | MCP server CRUD — merges config-file servers with Postgres-stored dynamic servers. |
| **McpClientManager** | Creates/destroys `McpSyncClient` instances per registered server, provides unified `ToolCallback[]`. Tracks health per server. |
| **AuditService** | Writes `chat_audit_log` and `tool_invocation_log` entries for every interaction. |
| **GroupAuthzService** | Checks JWT group claims against `allowed_group` table. |
| **Built-in Tools** | `@Tool` annotated Spring beans (Jira, etc.) — called directly by the LLM without MCP overhead. |

## 4. Data Model

### 4.1 `mcp_server_registration`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID (PK) | |
| `name` | VARCHAR(100) | Unique display name |
| `description` | TEXT | What this server provides |
| `transport_type` | VARCHAR(20) | `SSE` or `STREAMABLE_HTTP` |
| `url` | VARCHAR(500) | Server endpoint URL |
| `headers` | TEXT (encrypted) | Optional auth headers (JSON), encrypted at rest |
| `enabled` | BOOLEAN | Toggle without deleting |
| `source` | VARCHAR(20) | `CONFIG` or `DYNAMIC` |
| `created_by` | VARCHAR(100) | Who registered it |
| `created_at` | TIMESTAMP | |
| `updated_at` | TIMESTAMP | |

### 4.2 `allowed_group`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID (PK) | |
| `group_name` | VARCHAR(200) | AD group name (from OIDC group claim) |
| `description` | TEXT | |
| `created_at` | TIMESTAMP | |

### 4.3 `built_in_tool_config`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID (PK) | |
| `tool_name` | VARCHAR(100) | e.g., `jira`, `confluence` |
| `config_json` | TEXT (encrypted) | Tool-specific config (URLs, credentials) |
| `enabled` | BOOLEAN | Toggle individual tools |
| `created_at` | TIMESTAMP | |
| `updated_at` | TIMESTAMP | |

### 4.4 `chat_audit_log`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID (PK) | |
| `session_id` | VARCHAR(100) | Chat session identifier |
| `user_id` | VARCHAR(100) | From OIDC token (sub claim) |
| `user_email` | VARCHAR(200) | From OIDC token (email claim) |
| `user_name` | VARCHAR(200) | From OIDC token (name claim) |
| `user_message` | TEXT | What the user asked |
| `ai_response` | TEXT | Final response returned to user |
| `created_at` | TIMESTAMP | |

### 4.5 `tool_invocation_log`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID (PK) | |
| `chat_audit_id` | UUID (FK) | Links to `chat_audit_log` |
| `tool_name` | VARCHAR(200) | e.g., `getJiraIssue` |
| `tool_source` | VARCHAR(20) | `BUILT_IN` or `MCP_SERVER` |
| `mcp_server_id` | UUID (FK, nullable) | If MCP-sourced, which server |
| `input_args` | TEXT | JSON of arguments sent to tool |
| `output_result` | TEXT | JSON of tool response |
| `status` | VARCHAR(20) | `SUCCESS`, `ERROR`, `TIMEOUT` |
| `duration_ms` | BIGINT | Execution time in milliseconds |
| `created_at` | TIMESTAMP | |

### 4.6 Relationships

```
chat_audit_log  1 ──── * tool_invocation_log
                               │
                               └──── optionally links to mcp_server_registration
```

## 5. API Design

### 5.1 Chat API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/chat` | Send message, get streamed SSE response |
| `DELETE` | `/api/chat/session` | Clear current session memory |

**Chat request/response:**

```json
// POST /api/chat — Request
{
  "message": "What's the status of PROJ-1234?",
  "sessionId": "abc-123"
}

// Response: SSE stream
event: tool_call
data: {"type": "tool_call", "tool": "getJiraIssue", "args": {"issueKey": "PROJ-1234"}}

event: message
data: {"type": "text", "content": "PROJ-1234 is an open bug assigned to..."}

event: done
data: {"type": "done"}
```

### 5.2 Admin API — MCP Server Management

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/admin/mcp-servers` | List all registered MCP servers |
| `POST` | `/api/admin/mcp-servers` | Register a new MCP server |
| `PUT` | `/api/admin/mcp-servers/{id}` | Update registration |
| `DELETE` | `/api/admin/mcp-servers/{id}` | Remove a server |
| `POST` | `/api/admin/mcp-servers/{id}/test` | Test connectivity |
| `POST` | `/api/admin/mcp-servers/{id}/refresh` | Re-discover tools |

### 5.3 Admin API — Access Control

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/admin/allowed-groups` | List allowed AD groups |
| `POST` | `/api/admin/allowed-groups` | Add an allowed group |
| `DELETE` | `/api/admin/allowed-groups/{id}` | Remove a group |

### 5.4 Admin API — Built-in Tools

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/admin/tools` | List built-in tools and status |
| `PUT` | `/api/admin/tools/{id}` | Update tool config / enable / disable |

### 5.5 Admin API — Audit Logs

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/admin/audit-logs` | Query audit logs (filter by user, date, tool) |
| `GET` | `/api/admin/audit-logs/{id}` | Single interaction with tool invocations |

## 6. Authentication & Authorization

### 6.1 Flow

```
User opens Streamlit UI
  → Streamlit redirects to OIDC provider (Azure AD)
  → User authenticates, receives ID token + access token (with group claims)
  → Streamlit stores token in session, sends as Bearer token on every API call
  → Spring Boot validates JWT, extracts groups
  → Custom filter checks groups against allowed_group table
  → Access granted or 403 Forbidden
```

### 6.2 Implementation

- Spring Security configured as OAuth2 Resource Server (JWT validation)
- Custom `AdGroupAuthFilter` extracts group claims from JWT and checks against `allowed_group` table in Postgres
- `UserContext` object holds current user info (user_id, name, email, groups) extracted from JWT claims, available throughout the request

## 7. Core Data Flow — Chat Message

1. User sends `POST /api/chat` with message and sessionId, Bearer JWT in header
2. `SecurityConfig` validates JWT; `AdGroupAuthFilter` checks AD groups
3. `ChatController` extracts `UserContext` from JWT claims
4. `ChatService` creates a `chat_audit_log` entry
5. `ChatService` gathers tools: built-in `@Tool` beans + `McpClientManager.getAllToolCallbacks()`
6. `ChatService` calls `chatClient.prompt(msg).toolCallbacks(allTools).advisors(memoryAdvisor).stream()`
7. LLM processes the message and decides which tool(s) to call
8. Tool execution: built-in tools run as direct method calls; MCP tools go through `McpSyncClient` → SSE/HTTP → downstream MCP server
9. Each tool invocation is logged to `tool_invocation_log`
10. LLM produces final answer (may call multiple tools in a loop)
11. `chat_audit_log` is updated with the final `ai_response`
12. Response streams back to Streamlit UI as SSE events

## 8. MCP Client Manager

The most critical custom component. Manages the lifecycle of MCP client connections.

**Responsibilities:**
- **Startup:** load servers from config file + Postgres, create `McpSyncClient` per server, initialize (tool discovery)
- **Register:** save to Postgres, create new client, initialize, add to cache
- **Remove:** close client, remove from cache, delete from Postgres
- **Refresh:** close existing client, recreate + reinitialize
- **Health tracking:** mark unreachable servers as unhealthy, retry periodically (60s), exclude unhealthy servers from tool collection
- **Tool aggregation:** `getAllToolCallbacks()` iterates all healthy clients, collects `SyncMcpToolCallback` per discovered tool, returns unified `ToolCallback[]`

**Internal state:** `Map<UUID, McpSyncClient>` client cache with health status per entry.

## 9. Session Memory

- In-memory `ConcurrentHashMap<String, ChatMemory>` mapping sessionId to Spring AI's `InMemoryChatMemory`
- Message window capped at 20 messages to bound token usage
- Evicted after 30 minutes idle
- Cleared explicitly via `DELETE /api/chat/session`
- Lost on server restart (acceptable per requirements)

## 10. Error Handling

### MCP Server Failures
- Unreachable at startup: log warning, mark unhealthy, don't block gateway startup
- Unreachable mid-conversation: LLM receives error as tool output, informs user gracefully
- Periodic health check retries for unhealthy servers

### LLM API Failures
- Retry with exponential backoff (Spring AI configuration)
- Circuit breaker via Resilience4j to avoid hammering a failing endpoint
- Clear SSE error event returned to Streamlit UI

### Authentication Failures
- Expired JWT → 401, Streamlit redirects to re-authenticate
- User not in allowed AD group → 403 with descriptive message

### Tool Execution Errors
- Built-in tools catch exceptions, return structured error messages to LLM
- All errors logged in `tool_invocation_log` with status `ERROR`

### Graceful Degradation
- All MCP servers down → gateway works with built-in tools only
- Built-in tool dependency down (e.g., Jira API) → that tool returns error, others still work
- LLM API down → clear error message to user, audit log still records the attempt

## 11. Testing Strategy

| Level | Approach |
|---|---|
| **Unit** | Mock `ChatClient`, MCP transports, external APIs. Test `ChatService`, `McpClientManager`, `AuditService`, `GroupAuthzService`, built-in tools. |
| **Integration** | Testcontainers (Postgres) for repository tests. `@SpringBootTest` with mock MCP server for end-to-end chat flow. Security integration tests for JWT + group filtering. |
| **Smoke** | `POST /api/admin/mcp-servers/{id}/test` as built-in connectivity test. `/actuator/health` with custom indicators for Postgres, LLM API, MCP server health. |

## 12. Deployment

### Docker Compose (3 containers)

| Container | Image | Port |
|---|---|---|
| **Streamlit UI** | Python 3.12 + Streamlit | 8501 |
| **Spring Boot MCP Gateway** | Java 21 | 8080 |
| **PostgreSQL 16** | postgres:16 | 5432 |

### Configuration
- `application.yml` — core Spring Boot config, LLM endpoint, default MCP servers
- Environment variables for secrets (OIDC client secret, DB password, LLM API key, Jira API token)
- Docker Compose `.env` file for local development

### Observability
- Spring Boot Actuator for health checks and metrics
- Structured JSON logging (Logback)
- Key metrics: chat requests/sec, tool invocations by type, MCP server latency, error rates

## 13. Technology Summary

| Component | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.4+, Spring AI 1.0+ |
| LLM Integration | Spring AI OpenAI ChatClient (custom enterprise endpoint) |
| MCP Client | `spring-ai-starter-mcp-client` (SSE + Streamable HTTP) |
| Auth | Spring Security OAuth2 Resource Server |
| Database | PostgreSQL 16, Spring Data JPA, Flyway migrations |
| Frontend | Streamlit (Python) |
| Built-in Tools | Spring AI `@Tool` annotated beans |
| Resilience | Resilience4j (circuit breaker, retry) |
| Deployment | Docker Compose |
| Testing | JUnit 5, Testcontainers, MockMvc |

## 14. Package Structure

```
com.company.mcpgateway
├── config/                     # SecurityConfig, OpenAiConfig, McpClientConfig, CorsConfig
├── controller/                 # ChatController, AdminController
├── service/                    # ChatService, McpRegistryService, McpClientManager, AuditService, GroupAuthzService
├── tools/                      # JiraTools, ConfluenceTools, ...
├── model/                      # JPA entities
├── repository/                 # Spring Data JPA repositories
├── dto/                        # Request/response DTOs
├── security/                   # AdGroupAuthFilter, UserContext
└── McpGatewayApplication       # Main class
```
