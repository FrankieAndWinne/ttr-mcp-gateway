# MCP Gateway

A department-level MCP (Model Context Protocol) Gateway that provides a chatbot UI for IT and business users to interact with MCP-powered tools — without needing to configure MCP in VS Code.

## Architecture

```
Streamlit UI ──► Spring Boot Backend ──► Downstream MCP Servers
  (Chat + Admin)    (Spring AI + MCP Client)     (Team A, B, C...)
                         │
                    Built-in Tools
                    (Jira, etc.)
                         │
                    PostgreSQL
                    (Registrations, Audit)
```

- **Streamlit UI** — Chatbot interface + admin pages for managing MCP servers, access control, and viewing audit logs
- **Spring Boot Backend** — Java 21, Spring AI with OpenAI-compatible LLM, MCP client for downstream servers, built-in `@Tool` beans
- **PostgreSQL** — Stores MCP server registrations, allowed AD groups, tool configs, and full audit trail

## Features

- Chat with an LLM that has access to MCP tools and built-in tools
- Dynamic MCP server registration (admin UI + config file)
- OAuth2/OIDC authentication with AD group-based access control
- Full audit trail (who asked what, which tools were called, responses)
- SSE streaming for real-time chat responses
- Built-in Jira integration (lookup issues, JQL search)
- Health monitoring for registered MCP servers

## Prerequisites

- Docker and Docker Compose
- An OIDC provider (e.g., Azure AD) with group claims
- An OpenAI-compatible LLM API endpoint
- (Optional) Jira instance for built-in Jira tools

## Quick Start

1. **Clone and configure:**

```bash
cp .env.example .env
# Edit .env with your actual values
```

2. **Start all services:**

```bash
docker compose up -d
```

3. **Access the application:**

| Service | URL |
|---------|-----|
| Chatbot UI | http://localhost:8501 |
| Admin UI | http://localhost:8501/admin |
| Backend API | http://localhost:8080 |
| Health Check | http://localhost:8080/actuator/health |

## Configuration

### Environment Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `DB_PASSWORD` | PostgreSQL password | `mcpgateway` |
| `OIDC_ISSUER_URI` | OIDC provider issuer URI | (required) |
| `OIDC_AUDIENCE` | Expected JWT audience | `mcp-gateway` |
| `OIDC_GROUPS_CLAIM` | JWT claim containing AD groups | `groups` |
| `LLM_API_KEY` | API key for the LLM endpoint | (required) |
| `LLM_BASE_URL` | OpenAI-compatible API base URL | (required) |
| `LLM_MODEL` | Model name to use | `gpt-4o` |
| `JIRA_BASE_URL` | Jira instance URL | `https://jira.company.com` |
| `JIRA_API_TOKEN` | Base64-encoded Jira API token | (optional) |

### MCP Server Registration

**Via config file:** Add servers to `application.yml` under `spring.ai.mcp.client` for servers that should always be available.

**Via admin UI:** Navigate to http://localhost:8501/admin, go to the "MCP Servers" tab, and register servers dynamically. Supports SSE and Streamable HTTP transports.

## Development

### Backend (Spring Boot)

```bash
cd backend
# Requires Java 21 and Maven
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

### Frontend (Streamlit)

```bash
cd frontend
pip install -r requirements.txt
BACKEND_URL=http://localhost:8080 streamlit run app.py
```

### Database Only

```bash
docker compose up postgres -d
```

## API Reference

### Chat

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/chat` | Send message, receive SSE stream |
| `DELETE` | `/api/chat/session?sessionId=...` | Clear session memory |

### Admin — MCP Servers

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/admin/mcp-servers` | List all servers |
| `POST` | `/api/admin/mcp-servers` | Register a server |
| `DELETE` | `/api/admin/mcp-servers/{id}` | Remove a server |
| `POST` | `/api/admin/mcp-servers/{id}/test` | Test connectivity |
| `POST` | `/api/admin/mcp-servers/{id}/refresh` | Re-discover tools |

### Admin — Access Control

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/admin/allowed-groups` | List allowed AD groups |
| `POST` | `/api/admin/allowed-groups` | Add a group |
| `DELETE` | `/api/admin/allowed-groups/{id}` | Remove a group |

### Admin — Audit Logs

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/admin/audit-logs` | Query logs (filter by user, date) |
| `GET` | `/api/admin/audit-logs/{id}` | Get detail with tool invocations |

## Project Structure

```
mcp-gateway/
├── backend/                        # Spring Boot application
│   ├── src/main/java/com/company/mcpgateway/
│   │   ├── config/                 # SecurityConfig, OpenAiConfig, BuiltInToolsConfig
│   │   ├── controller/             # ChatController, AdminController
│   │   ├── dto/                    # ChatRequest, ChatEvent, McpServerDto, AuditLogDto
│   │   ├── model/                  # JPA entities
│   │   ├── repository/             # Spring Data JPA repositories
│   │   ├── security/               # UserContext, AdGroupAuthFilter
│   │   ├── service/                # ChatService, McpClientManager, AuditService, etc.
│   │   └── tools/                  # Built-in tools (JiraTools)
│   ├── src/main/resources/
│   │   ├── db/migration/           # Flyway SQL migrations
│   │   ├── application.yml
│   │   └── application-dev.yml
│   ├── Dockerfile
│   └── pom.xml
├── frontend/                       # Streamlit application
│   ├── app.py                      # Chatbot UI
│   ├── pages/admin.py              # Admin UI
│   ├── requirements.txt
│   └── Dockerfile
├── docs/plans/                     # Design and implementation docs
├── docker-compose.yml
├── .env.example
└── README.md
```

## Tech Stack

| Component | Technology |
|-----------|-----------|
| Backend | Java 21, Spring Boot 3.4, Spring AI 1.0 |
| LLM | OpenAI-compatible API (configurable endpoint) |
| MCP Client | Spring AI MCP Client (SSE + Streamable HTTP) |
| Auth | Spring Security OAuth2 Resource Server |
| Database | PostgreSQL 16, Spring Data JPA, Flyway |
| Frontend | Streamlit (Python 3.12) |
| Deployment | Docker Compose |
