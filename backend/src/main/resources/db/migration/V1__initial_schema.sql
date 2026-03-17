CREATE TABLE mcp_server_registration (
    id              UUID PRIMARY KEY,
    name            VARCHAR(100) NOT NULL UNIQUE,
    description     TEXT,
    transport_type  VARCHAR(20) NOT NULL,
    url             VARCHAR(500) NOT NULL,
    headers         TEXT,
    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    source          VARCHAR(20) NOT NULL DEFAULT 'DYNAMIC',
    created_by      VARCHAR(100),
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_transport_type CHECK (transport_type IN ('SSE', 'STREAMABLE_HTTP')),
    CONSTRAINT chk_source CHECK (source IN ('CONFIG', 'DYNAMIC'))
);

CREATE TABLE allowed_group (
    id          UUID PRIMARY KEY,
    group_name  VARCHAR(200) NOT NULL UNIQUE,
    description TEXT,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE built_in_tool_config (
    id          UUID PRIMARY KEY,
    tool_name   VARCHAR(100) NOT NULL UNIQUE,
    config_json TEXT,
    enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE chat_audit_log (
    id           UUID PRIMARY KEY,
    session_id   VARCHAR(100) NOT NULL,
    user_id      VARCHAR(100) NOT NULL,
    user_email   VARCHAR(200),
    user_name    VARCHAR(200),
    user_message TEXT NOT NULL,
    ai_response  TEXT,
    created_at   TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_chat_audit_user_id ON chat_audit_log(user_id);
CREATE INDEX idx_chat_audit_created_at ON chat_audit_log(created_at);
CREATE INDEX idx_chat_audit_session_id ON chat_audit_log(session_id);

CREATE TABLE tool_invocation_log (
    id             UUID PRIMARY KEY,
    chat_audit_id  UUID NOT NULL REFERENCES chat_audit_log(id),
    tool_name      VARCHAR(200) NOT NULL,
    tool_source    VARCHAR(20) NOT NULL,
    mcp_server_id  UUID REFERENCES mcp_server_registration(id) ON DELETE SET NULL,
    input_args     TEXT,
    output_result  TEXT,
    status         VARCHAR(20) NOT NULL,
    duration_ms    BIGINT,
    created_at     TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_tool_source CHECK (tool_source IN ('BUILT_IN', 'MCP_SERVER')),
    CONSTRAINT chk_status CHECK (status IN ('SUCCESS', 'ERROR', 'TIMEOUT'))
);

CREATE INDEX idx_tool_invocation_chat_audit ON tool_invocation_log(chat_audit_id);
CREATE INDEX idx_tool_invocation_tool_name ON tool_invocation_log(tool_name);
CREATE INDEX idx_tool_invocation_created_at ON tool_invocation_log(created_at);
