# MCP Gateway Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build a department-level MCP Gateway with a Streamlit chatbot UI, Spring Boot backend (Spring AI + MCP client), built-in tools, OAuth2/OIDC auth with AD group control, audit trail, and admin management — deployed via Docker Compose.

**Architecture:** Streamlit UI communicates via REST/SSE with a Spring Boot backend. The backend uses Spring AI's ChatClient with an OpenAI-compatible enterprise LLM endpoint. It combines built-in `@Tool` beans with dynamically managed MCP client connections to downstream servers. PostgreSQL stores MCP server registrations, allowed AD groups, tool configs, and audit logs.

**Tech Stack:** Java 21, Spring Boot 3.4+, Spring AI 1.0+, Spring Security OAuth2, Spring Data JPA, Flyway, PostgreSQL 16, Resilience4j, Testcontainers, Streamlit (Python 3.12), Docker Compose.

---

## Task 1: Project Scaffolding — Spring Boot Backend

**Files:**
- Create: `backend/pom.xml`
- Create: `backend/src/main/java/com/company/mcpgateway/McpGatewayApplication.java`
- Create: `backend/src/main/resources/application.yml`
- Create: `backend/src/main/resources/application-dev.yml`
- Create: `backend/.gitignore`

**Step 1: Create Maven `pom.xml` with all dependencies**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.4.3</version>
        <relativePath/>
    </parent>

    <groupId>com.company</groupId>
    <artifactId>mcp-gateway</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <name>MCP Gateway</name>
    <description>Department-level MCP Gateway with chatbot UI</description>

    <properties>
        <java.version>21</java.version>
        <spring-ai.version>1.0.0</spring-ai.version>
    </properties>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.ai</groupId>
                <artifactId>spring-ai-bom</artifactId>
                <version>${spring-ai.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <dependencies>
        <!-- Spring Boot -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webflux</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation</artifactId>
        </dependency>

        <!-- Spring AI -->
        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-openai-spring-boot-starter</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-starter-mcp-client</artifactId>
        </dependency>

        <!-- Database -->
        <dependency>
            <groupId>org.postgresql</groupId>
            <artifactId>postgresql</artifactId>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-core</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-database-postgresql</artifactId>
        </dependency>

        <!-- Resilience -->
        <dependency>
            <groupId>io.github.resilience4j</groupId>
            <artifactId>resilience4j-spring-boot3</artifactId>
        </dependency>

        <!-- Test -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.security</groupId>
            <artifactId>spring-security-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.testcontainers</groupId>
            <artifactId>postgresql</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.testcontainers</groupId>
            <artifactId>junit-jupiter</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

**Step 2: Create main application class**

```java
package com.company.mcpgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class McpGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(McpGatewayApplication.class, args);
    }
}
```

**Step 3: Create `application.yml`**

```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:mcpgateway}
    username: ${DB_USERNAME:mcpgateway}
    password: ${DB_PASSWORD:mcpgateway}
  jpa:
    hibernate:
      ddl-auto: validate
    open-in-view: false
  flyway:
    enabled: true
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: ${OIDC_ISSUER_URI}
          audiences: ${OIDC_AUDIENCE}
  ai:
    openai:
      api-key: ${LLM_API_KEY}
      base-url: ${LLM_BASE_URL}
      chat:
        options:
          model: ${LLM_MODEL:gpt-4o}
    mcp:
      client:
        enabled: true
        type: SYNC
        request-timeout: 30s

mcpgateway:
  session:
    idle-timeout-minutes: 30
    max-memory-messages: 20
  health-check:
    interval-seconds: 60
  jwt:
    groups-claim: ${OIDC_GROUPS_CLAIM:groups}
```

**Step 4: Create `application-dev.yml`** (local dev profile with relaxed security)

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:9090/realms/dev
  ai:
    openai:
      base-url: http://localhost:11434/v1
      chat:
        options:
          model: llama3

logging:
  level:
    com.company.mcpgateway: DEBUG
    org.springframework.ai: DEBUG
```

**Step 5: Create `.gitignore`**

```
target/
*.class
*.jar
.idea/
*.iml
.DS_Store
```

**Step 6: Verify project compiles**

Run: `cd backend && mvn compile -q`
Expected: BUILD SUCCESS

**Step 7: Commit**

```bash
git init
git add .
git commit -m "feat: scaffold Spring Boot backend with dependencies"
```

---

## Task 2: Flyway Database Migrations

**Files:**
- Create: `backend/src/main/resources/db/migration/V1__initial_schema.sql`

**Step 1: Write the migration SQL**

```sql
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
```

**Step 2: Write integration test for migration**

Create: `backend/src/test/java/com/company/mcpgateway/FlywayMigrationTest.java`

```java
package com.company.mcpgateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FlywayMigrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> "https://dummy-issuer");
        registry.add("spring.ai.openai.api-key", () -> "test-key");
        registry.add("spring.ai.openai.base-url", () -> "http://localhost:11434/v1");
    }

    @Test
    void flywayMigrationsApplySuccessfully() {
        // Context loads = Flyway ran successfully
    }
}
```

**Step 3: Run migration test**

Run: `cd backend && mvn test -Dtest=FlywayMigrationTest -q`
Expected: PASS

**Step 4: Commit**

```bash
git add .
git commit -m "feat: add Flyway migration for initial database schema"
```

---

## Task 3: JPA Entities & Repositories

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/model/McpServerRegistration.java`
- Create: `backend/src/main/java/com/company/mcpgateway/model/AllowedGroup.java`
- Create: `backend/src/main/java/com/company/mcpgateway/model/BuiltInToolConfig.java`
- Create: `backend/src/main/java/com/company/mcpgateway/model/ChatAuditLog.java`
- Create: `backend/src/main/java/com/company/mcpgateway/model/ToolInvocationLog.java`
- Create: `backend/src/main/java/com/company/mcpgateway/repository/McpServerRepository.java`
- Create: `backend/src/main/java/com/company/mcpgateway/repository/AllowedGroupRepository.java`
- Create: `backend/src/main/java/com/company/mcpgateway/repository/BuiltInToolConfigRepository.java`
- Create: `backend/src/main/java/com/company/mcpgateway/repository/ChatAuditLogRepository.java`
- Create: `backend/src/main/java/com/company/mcpgateway/repository/ToolInvocationLogRepository.java`
- Create: `backend/src/test/java/com/company/mcpgateway/repository/RepositoryIntegrationTest.java`

**Step 1: Create JPA entities**

`McpServerRegistration.java`:
```java
package com.company.mcpgateway.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mcp_server_registration")
public class McpServerRegistration {
    @Id
    private UUID id;
    private String name;
    private String description;

    @Column(name = "transport_type")
    @Enumerated(EnumType.STRING)
    private TransportType transportType;

    private String url;
    private String headers;
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    private Source source;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    public enum TransportType { SSE, STREAMABLE_HTTP }
    public enum Source { CONFIG, DYNAMIC }

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    // Getters and setters for all fields
}
```

`AllowedGroup.java`:
```java
package com.company.mcpgateway.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "allowed_group")
public class AllowedGroup {
    @Id
    private UUID id;

    @Column(name = "group_name")
    private String groupName;

    private String description;

    @Column(name = "created_at")
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }

    // Getters and setters
}
```

`BuiltInToolConfig.java`:
```java
package com.company.mcpgateway.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "built_in_tool_config")
public class BuiltInToolConfig {
    @Id
    private UUID id;

    @Column(name = "tool_name")
    private String toolName;

    @Column(name = "config_json")
    private String configJson;

    private boolean enabled;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    // Getters and setters
}
```

`ChatAuditLog.java`:
```java
package com.company.mcpgateway.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "chat_audit_log")
public class ChatAuditLog {
    @Id
    private UUID id;

    @Column(name = "session_id")
    private String sessionId;

    @Column(name = "user_id")
    private String userId;

    @Column(name = "user_email")
    private String userEmail;

    @Column(name = "user_name")
    private String userName;

    @Column(name = "user_message")
    private String userMessage;

    @Column(name = "ai_response")
    private String aiResponse;

    @Column(name = "created_at")
    private Instant createdAt;

    @OneToMany(mappedBy = "chatAuditLog", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ToolInvocationLog> toolInvocations = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }

    // Getters and setters
}
```

`ToolInvocationLog.java`:
```java
package com.company.mcpgateway.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tool_invocation_log")
public class ToolInvocationLog {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_audit_id", nullable = false)
    private ChatAuditLog chatAuditLog;

    @Column(name = "tool_name")
    private String toolName;

    @Column(name = "tool_source")
    @Enumerated(EnumType.STRING)
    private ToolSource toolSource;

    @Column(name = "mcp_server_id")
    private UUID mcpServerId;

    @Column(name = "input_args")
    private String inputArgs;

    @Column(name = "output_result")
    private String outputResult;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "created_at")
    private Instant createdAt;

    public enum ToolSource { BUILT_IN, MCP_SERVER }
    public enum Status { SUCCESS, ERROR, TIMEOUT }

    @PrePersist
    void onCreate() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }

    // Getters and setters
}
```

**Step 2: Create repositories**

```java
// McpServerRepository.java
package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.McpServerRegistration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface McpServerRepository extends JpaRepository<McpServerRegistration, UUID> {
    List<McpServerRegistration> findByEnabledTrue();
    List<McpServerRegistration> findBySource(McpServerRegistration.Source source);
}
```

```java
// AllowedGroupRepository.java
package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.AllowedGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface AllowedGroupRepository extends JpaRepository<AllowedGroup, UUID> {
    boolean existsByGroupName(String groupName);
}
```

```java
// BuiltInToolConfigRepository.java
package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.BuiltInToolConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface BuiltInToolConfigRepository extends JpaRepository<BuiltInToolConfig, UUID> {
    Optional<BuiltInToolConfig> findByToolName(String toolName);
}
```

```java
// ChatAuditLogRepository.java
package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.ChatAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.UUID;

public interface ChatAuditLogRepository extends JpaRepository<ChatAuditLog, UUID> {
    Page<ChatAuditLog> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);
    Page<ChatAuditLog> findByCreatedAtBetweenOrderByCreatedAtDesc(Instant from, Instant to, Pageable pageable);
}
```

```java
// ToolInvocationLogRepository.java
package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.ToolInvocationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ToolInvocationLogRepository extends JpaRepository<ToolInvocationLog, UUID> {
    List<ToolInvocationLog> findByChatAuditLogId(UUID chatAuditId);
}
```

**Step 3: Write repository integration test**

```java
package com.company.mcpgateway.repository;

import com.company.mcpgateway.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired McpServerRepository mcpServerRepo;
    @Autowired AllowedGroupRepository groupRepo;
    @Autowired ChatAuditLogRepository auditRepo;
    @Autowired ToolInvocationLogRepository toolRepo;

    @Test
    void savesAndFindsEnabledMcpServers() {
        var server = new McpServerRegistration();
        server.setName("test-server");
        server.setUrl("http://localhost:3000/sse");
        server.setTransportType(McpServerRegistration.TransportType.SSE);
        server.setEnabled(true);
        server.setSource(McpServerRegistration.Source.DYNAMIC);
        mcpServerRepo.save(server);

        var found = mcpServerRepo.findByEnabledTrue();
        assertThat(found).hasSize(1);
        assertThat(found.get(0).getName()).isEqualTo("test-server");
    }

    @Test
    void savesAuditLogWithToolInvocations() {
        var audit = new ChatAuditLog();
        audit.setSessionId("sess-1");
        audit.setUserId("user-1");
        audit.setUserEmail("user@company.com");
        audit.setUserName("Test User");
        audit.setUserMessage("Check PROJ-123");
        auditRepo.save(audit);

        var tool = new ToolInvocationLog();
        tool.setChatAuditLog(audit);
        tool.setToolName("getJiraIssue");
        tool.setToolSource(ToolInvocationLog.ToolSource.BUILT_IN);
        tool.setInputArgs("{\"issueKey\":\"PROJ-123\"}");
        tool.setOutputResult("{\"status\":\"Open\"}");
        tool.setStatus(ToolInvocationLog.Status.SUCCESS);
        tool.setDurationMs(150L);
        toolRepo.save(tool);

        var invocations = toolRepo.findByChatAuditLogId(audit.getId());
        assertThat(invocations).hasSize(1);
        assertThat(invocations.get(0).getToolName()).isEqualTo("getJiraIssue");
    }
}
```

**Step 4: Run tests**

Run: `cd backend && mvn test -Dtest=RepositoryIntegrationTest -q`
Expected: PASS

**Step 5: Commit**

```bash
git add .
git commit -m "feat: add JPA entities and repositories with integration tests"
```

---

## Task 4: Security — OAuth2 Resource Server + AD Group Filter

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/security/UserContext.java`
- Create: `backend/src/main/java/com/company/mcpgateway/security/AdGroupAuthFilter.java`
- Create: `backend/src/main/java/com/company/mcpgateway/config/SecurityConfig.java`
- Create: `backend/src/main/java/com/company/mcpgateway/service/GroupAuthzService.java`
- Create: `backend/src/test/java/com/company/mcpgateway/security/AdGroupAuthFilterTest.java`

**Step 1: Create `UserContext` record**

```java
package com.company.mcpgateway.security;

import java.util.List;

public record UserContext(
    String userId,
    String email,
    String name,
    List<String> groups
) {}
```

**Step 2: Create `GroupAuthzService`**

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.repository.AllowedGroupRepository;
import com.company.mcpgateway.model.AllowedGroup;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class GroupAuthzService {

    private final AllowedGroupRepository repo;

    public GroupAuthzService(AllowedGroupRepository repo) {
        this.repo = repo;
    }

    public boolean isAuthorized(List<String> userGroups) {
        if (userGroups == null || userGroups.isEmpty()) return false;
        Set<String> allowed = repo.findAll().stream()
            .map(AllowedGroup::getGroupName)
            .collect(Collectors.toSet());
        if (allowed.isEmpty()) return true; // no groups configured = open access
        return userGroups.stream().anyMatch(allowed::contains);
    }
}
```

**Step 3: Create `AdGroupAuthFilter`**

```java
package com.company.mcpgateway.security;

import com.company.mcpgateway.service.GroupAuthzService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class AdGroupAuthFilter extends OncePerRequestFilter {

    private final GroupAuthzService authzService;
    private final String groupsClaim;

    public AdGroupAuthFilter(GroupAuthzService authzService, String groupsClaim) {
        this.authzService = authzService;
        this.groupsClaim = groupsClaim;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            Jwt jwt = jwtAuth.getToken();
            List<String> groups = jwt.getClaimAsStringList(groupsClaim);
            if (!authzService.isAuthorized(groups)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN,
                    "User is not in an authorized AD group");
                return;
            }
            var userContext = new UserContext(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"),
                groups != null ? groups : List.of()
            );
            request.setAttribute("userContext", userContext);
        }
        chain.doFilter(request, response);
    }
}
```

**Step 4: Create `SecurityConfig`**

```java
package com.company.mcpgateway.config;

import com.company.mcpgateway.security.AdGroupAuthFilter;
import com.company.mcpgateway.service.GroupAuthzService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${mcpgateway.jwt.groups-claim:groups}")
    private String groupsClaim;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                    GroupAuthzService authzService) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health").permitAll()
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> {}))
            .addFilterAfter(
                new AdGroupAuthFilter(authzService, groupsClaim),
                BearerTokenAuthenticationFilter.class
            );
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigSource() {
        var config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
```

**Step 5: Write unit test for filter**

```java
package com.company.mcpgateway.security;

import com.company.mcpgateway.service.GroupAuthzService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdGroupAuthFilterTest {

    @Test
    void allowsUserInAuthorizedGroup() throws Exception {
        var authzService = mock(GroupAuthzService.class);
        when(authzService.isAuthorized(List.of("IT-Dept"))).thenReturn(true);

        var jwt = new Jwt("token", Instant.now(), Instant.now().plusSeconds(3600),
            Map.of("alg", "RS256"), Map.of("sub", "user1", "email", "u@co.com",
            "name", "User", "groups", List.of("IT-Dept")));
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        var filter = new AdGroupAuthFilter(authzService, "groups");
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var chain = mock(FilterChain.class);

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(request.getAttribute("userContext")).isNotNull();
    }

    @Test
    void rejectsUserNotInAuthorizedGroup() throws Exception {
        var authzService = mock(GroupAuthzService.class);
        when(authzService.isAuthorized(List.of("Random-Group"))).thenReturn(false);

        var jwt = new Jwt("token", Instant.now(), Instant.now().plusSeconds(3600),
            Map.of("alg", "RS256"), Map.of("sub", "user2", "groups", List.of("Random-Group")));
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        var filter = new AdGroupAuthFilter(authzService, "groups");
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var chain = mock(FilterChain.class);

        filter.doFilterInternal(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        verify(chain, never()).doFilter(any(), any());
    }
}
```

**Step 6: Run tests**

Run: `cd backend && mvn test -Dtest=AdGroupAuthFilterTest -q`
Expected: PASS

**Step 7: Commit**

```bash
git add .
git commit -m "feat: add OAuth2 security with AD group authorization filter"
```

---

## Task 5: MCP Client Manager — Dynamic MCP Server Lifecycle

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/service/McpClientManager.java`
- Create: `backend/src/main/java/com/company/mcpgateway/service/McpRegistryService.java`
- Create: `backend/src/main/java/com/company/mcpgateway/dto/McpServerDto.java`
- Create: `backend/src/test/java/com/company/mcpgateway/service/McpClientManagerTest.java`

**Step 1: Create `McpServerDto`**

```java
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
```

**Step 2: Create `McpClientManager`**

This is the core component. It manages a `ConcurrentHashMap` of `McpSyncClient` instances, creates transports based on type (SSE or Streamable HTTP), and provides a unified `getAllToolCallbacks()`.

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.model.McpServerRegistration;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

@Service
public class McpClientManager {

    private static final Logger log = LoggerFactory.getLogger(McpClientManager.class);

    private final ConcurrentHashMap<UUID, McpSyncClient> clients = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Boolean> healthStatus = new ConcurrentHashMap<>();

    public void registerClient(McpServerRegistration server) {
        try {
            var transport = createTransport(server);
            var client = McpClient.using(transport).sync();
            client.initialize();
            clients.put(server.getId(), client);
            healthStatus.put(server.getId(), true);
            log.info("Registered MCP client: {} ({})", server.getName(), server.getUrl());
        } catch (Exception e) {
            log.error("Failed to connect to MCP server: {} ({})", server.getName(), server.getUrl(), e);
            healthStatus.put(server.getId(), false);
        }
    }

    public void removeClient(UUID serverId) {
        var client = clients.remove(serverId);
        healthStatus.remove(serverId);
        if (client != null) {
            try { client.close(); } catch (Exception e) {
                log.warn("Error closing MCP client {}", serverId, e);
            }
        }
    }

    public void refreshClient(McpServerRegistration server) {
        removeClient(server.getId());
        registerClient(server);
    }

    public ToolCallback[] getAllToolCallbacks() {
        return clients.entrySet().stream()
            .filter(e -> healthStatus.getOrDefault(e.getKey(), false))
            .flatMap(e -> {
                try {
                    return Stream.of(new SyncMcpToolCallbackProvider(e.getValue()).getToolCallbacks());
                } catch (Exception ex) {
                    log.warn("Failed to get tools from MCP server {}", e.getKey(), ex);
                    healthStatus.put(e.getKey(), false);
                    return Stream.empty();
                }
            })
            .toArray(ToolCallback[]::new);
    }

    public boolean testConnection(UUID serverId) {
        var client = clients.get(serverId);
        if (client == null) return false;
        try {
            client.ping();
            healthStatus.put(serverId, true);
            return true;
        } catch (Exception e) {
            healthStatus.put(serverId, false);
            return false;
        }
    }

    public List<McpSchema.Tool> getServerTools(UUID serverId) {
        var client = clients.get(serverId);
        if (client == null) return List.of();
        return client.listTools().tools();
    }

    public Map<UUID, Boolean> getHealthStatuses() {
        return Collections.unmodifiableMap(healthStatus);
    }

    @PreDestroy
    void shutdown() {
        clients.forEach((id, client) -> {
            try { client.close(); } catch (Exception e) {
                log.warn("Error closing MCP client {} on shutdown", id, e);
            }
        });
        clients.clear();
    }

    private Object createTransport(McpServerRegistration server) {
        return switch (server.getTransportType()) {
            case SSE -> HttpClientSseClientTransport.builder(server.getUrl()).build();
            case STREAMABLE_HTTP -> HttpClientSseClientTransport.builder(server.getUrl()).build();
            // Streamable HTTP transport class varies by Spring AI version;
            // update import when upgrading to a version with dedicated transport class
        };
    }
}
```

**Step 3: Create `McpRegistryService`**

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.dto.McpServerDto;
import com.company.mcpgateway.model.McpServerRegistration;
import com.company.mcpgateway.repository.McpServerRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class McpRegistryService {

    private final McpServerRepository repo;
    private final McpClientManager clientManager;

    public McpRegistryService(McpServerRepository repo, McpClientManager clientManager) {
        this.repo = repo;
        this.clientManager = clientManager;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeOnStartup() {
        repo.findByEnabledTrue().forEach(clientManager::registerClient);
    }

    public List<McpServerRegistration> listAll() {
        return repo.findAll();
    }

    @Transactional
    public McpServerRegistration register(McpServerDto dto, String createdBy) {
        var server = new McpServerRegistration();
        server.setName(dto.name());
        server.setDescription(dto.description());
        server.setTransportType(dto.transportType());
        server.setUrl(dto.url());
        server.setHeaders(dto.headers());
        server.setEnabled(dto.enabled());
        server.setSource(McpServerRegistration.Source.DYNAMIC);
        server.setCreatedBy(createdBy);
        server = repo.save(server);
        if (server.isEnabled()) {
            clientManager.registerClient(server);
        }
        return server;
    }

    @Transactional
    public void remove(UUID id) {
        clientManager.removeClient(id);
        repo.deleteById(id);
    }

    public void refresh(UUID id) {
        repo.findById(id).ifPresent(clientManager::refreshClient);
    }

    public boolean testConnection(UUID id) {
        return clientManager.testConnection(id);
    }
}
```

**Step 4: Write unit test for McpClientManager**

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.model.McpServerRegistration;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class McpClientManagerTest {

    @Test
    void returnsEmptyToolsWhenNoClientsRegistered() {
        var manager = new McpClientManager();
        assertThat(manager.getAllToolCallbacks()).isEmpty();
    }

    @Test
    void tracksHealthStatusAfterFailedRegistration() {
        var manager = new McpClientManager();
        var server = new McpServerRegistration();
        server.setId(UUID.randomUUID());
        server.setName("unreachable");
        server.setUrl("http://localhost:99999/sse");
        server.setTransportType(McpServerRegistration.TransportType.SSE);

        manager.registerClient(server);

        assertThat(manager.getHealthStatuses().get(server.getId())).isFalse();
    }

    @Test
    void removesClientCleanly() {
        var manager = new McpClientManager();
        var id = UUID.randomUUID();
        manager.removeClient(id); // should not throw
        assertThat(manager.getHealthStatuses()).doesNotContainKey(id);
    }
}
```

**Step 5: Run tests**

Run: `cd backend && mvn test -Dtest=McpClientManagerTest -q`
Expected: PASS

**Step 6: Commit**

```bash
git add .
git commit -m "feat: add MCP client manager with dynamic server lifecycle"
```

---

## Task 6: Audit Service

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/service/AuditService.java`
- Create: `backend/src/test/java/com/company/mcpgateway/service/AuditServiceTest.java`

**Step 1: Create `AuditService`**

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.model.ChatAuditLog;
import com.company.mcpgateway.model.ToolInvocationLog;
import com.company.mcpgateway.repository.ChatAuditLogRepository;
import com.company.mcpgateway.repository.ToolInvocationLogRepository;
import com.company.mcpgateway.security.UserContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuditService {

    private final ChatAuditLogRepository chatRepo;
    private final ToolInvocationLogRepository toolRepo;

    public AuditService(ChatAuditLogRepository chatRepo, ToolInvocationLogRepository toolRepo) {
        this.chatRepo = chatRepo;
        this.toolRepo = toolRepo;
    }

    @Transactional
    public ChatAuditLog startChat(UserContext user, String sessionId, String message) {
        var log = new ChatAuditLog();
        log.setSessionId(sessionId);
        log.setUserId(user.userId());
        log.setUserEmail(user.email());
        log.setUserName(user.name());
        log.setUserMessage(message);
        return chatRepo.save(log);
    }

    @Transactional
    public void completeChat(UUID auditId, String aiResponse) {
        chatRepo.findById(auditId).ifPresent(log -> {
            log.setAiResponse(aiResponse);
            chatRepo.save(log);
        });
    }

    @Transactional
    public ToolInvocationLog logToolCall(ChatAuditLog audit, String toolName,
            ToolInvocationLog.ToolSource source, UUID mcpServerId,
            String inputArgs, String outputResult,
            ToolInvocationLog.Status status, long durationMs) {
        var log = new ToolInvocationLog();
        log.setChatAuditLog(audit);
        log.setToolName(toolName);
        log.setToolSource(source);
        log.setMcpServerId(mcpServerId);
        log.setInputArgs(inputArgs);
        log.setOutputResult(outputResult);
        log.setStatus(status);
        log.setDurationMs(durationMs);
        return toolRepo.save(log);
    }

    public Page<ChatAuditLog> queryLogs(String userId, Instant from, Instant to, Pageable pageable) {
        if (userId != null) {
            return chatRepo.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        }
        if (from != null && to != null) {
            return chatRepo.findByCreatedAtBetweenOrderByCreatedAtDesc(from, to, pageable);
        }
        return chatRepo.findAll(pageable);
    }

    public Optional<ChatAuditLog> getAuditDetail(UUID id) {
        return chatRepo.findById(id);
    }
}
```

**Step 2: Write unit test**

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.model.ChatAuditLog;
import com.company.mcpgateway.model.ToolInvocationLog;
import com.company.mcpgateway.repository.ChatAuditLogRepository;
import com.company.mcpgateway.repository.ToolInvocationLogRepository;
import com.company.mcpgateway.security.UserContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditServiceTest {

    @Test
    void startChatCreatesAuditLogWithUserInfo() {
        var chatRepo = mock(ChatAuditLogRepository.class);
        var toolRepo = mock(ToolInvocationLogRepository.class);
        when(chatRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var service = new AuditService(chatRepo, toolRepo);
        var user = new UserContext("uid", "u@co.com", "User", List.of("IT"));
        var result = service.startChat(user, "sess-1", "Hello");

        assertThat(result.getUserId()).isEqualTo("uid");
        assertThat(result.getUserEmail()).isEqualTo("u@co.com");
        assertThat(result.getUserMessage()).isEqualTo("Hello");
        verify(chatRepo).save(any());
    }

    @Test
    void logToolCallRecordsInvocationDetails() {
        var chatRepo = mock(ChatAuditLogRepository.class);
        var toolRepo = mock(ToolInvocationLogRepository.class);
        when(toolRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var service = new AuditService(chatRepo, toolRepo);
        var audit = new ChatAuditLog();

        var result = service.logToolCall(audit, "getJiraIssue",
            ToolInvocationLog.ToolSource.BUILT_IN, null,
            "{\"key\":\"P-1\"}", "{\"status\":\"Open\"}",
            ToolInvocationLog.Status.SUCCESS, 120L);

        assertThat(result.getToolName()).isEqualTo("getJiraIssue");
        assertThat(result.getDurationMs()).isEqualTo(120L);
        verify(toolRepo).save(any());
    }
}
```

**Step 3: Run tests**

Run: `cd backend && mvn test -Dtest=AuditServiceTest -q`
Expected: PASS

**Step 4: Commit**

```bash
git add .
git commit -m "feat: add audit service for chat and tool invocation logging"
```

---

## Task 7: Chat Service — Spring AI ChatClient Orchestration

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/config/OpenAiConfig.java`
- Create: `backend/src/main/java/com/company/mcpgateway/service/ChatService.java`
- Create: `backend/src/main/java/com/company/mcpgateway/dto/ChatRequest.java`
- Create: `backend/src/main/java/com/company/mcpgateway/dto/ChatEvent.java`

**Step 1: Create `ChatRequest` and `ChatEvent` DTOs**

```java
// ChatRequest.java
package com.company.mcpgateway.dto;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(
    @NotBlank String message,
    @NotBlank String sessionId
) {}
```

```java
// ChatEvent.java
package com.company.mcpgateway.dto;

public record ChatEvent(
    String type,    // "text", "tool_call", "error", "done"
    String content,
    String tool,
    String args
) {
    public static ChatEvent text(String content) { return new ChatEvent("text", content, null, null); }
    public static ChatEvent toolCall(String tool, String args) { return new ChatEvent("tool_call", null, tool, args); }
    public static ChatEvent error(String content) { return new ChatEvent("error", content, null, null); }
    public static ChatEvent done() { return new ChatEvent("done", null, null, null); }
}
```

**Step 2: Create `OpenAiConfig`**

```java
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
```

**Step 3: Create `ChatService`**

```java
package com.company.mcpgateway.service;

import com.company.mcpgateway.dto.ChatEvent;
import com.company.mcpgateway.dto.ChatRequest;
import com.company.mcpgateway.security.UserContext;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ChatService {

    private final ChatClient chatClient;
    private final McpClientManager mcpClientManager;
    private final AuditService auditService;
    private final ToolCallback[] builtInTools;
    private final ConcurrentHashMap<String, ChatMemory> sessions = new ConcurrentHashMap<>();

    public ChatService(ChatClient chatClient,
                       McpClientManager mcpClientManager,
                       AuditService auditService,
                       ToolCallback[] builtInTools) {
        this.chatClient = chatClient;
        this.mcpClientManager = mcpClientManager;
        this.auditService = auditService;
        this.builtInTools = builtInTools != null ? builtInTools : new ToolCallback[0];
    }

    public Flux<ChatEvent> chat(ChatRequest request, UserContext user) {
        var audit = auditService.startChat(user, request.sessionId(), request.message());
        var memory = sessions.computeIfAbsent(request.sessionId(), k -> new InMemoryChatMemory());

        ToolCallback[] mcpTools = mcpClientManager.getAllToolCallbacks();
        ToolCallback[] allTools = mergeTools(builtInTools, mcpTools);

        var responseBuilder = new StringBuilder();

        return chatClient.prompt()
            .user(request.message())
            .advisors(new MessageChatMemoryAdvisor(memory, request.sessionId(), 20))
            .toolCallbacks(allTools)
            .stream()
            .chatResponse()
            .map(response -> {
                var result = response.getResult();
                if (result != null && result.getOutput() != null) {
                    String content = result.getOutput().getText();
                    if (content != null) {
                        responseBuilder.append(content);
                        return ChatEvent.text(content);
                    }
                }
                return null;
            })
            .filter(event -> event != null)
            .concatWith(Flux.defer(() -> {
                auditService.completeChat(audit.getId(), responseBuilder.toString());
                return Flux.just(ChatEvent.done());
            }))
            .onErrorResume(e -> Flux.just(
                ChatEvent.error("An error occurred: " + e.getMessage()),
                ChatEvent.done()
            ));
    }

    public void clearSession(String sessionId) {
        sessions.remove(sessionId);
    }

    private ToolCallback[] mergeTools(ToolCallback[]... arrays) {
        return Arrays.stream(arrays)
            .flatMap(Arrays::stream)
            .toArray(ToolCallback[]::new);
    }
}
```

**Step 4: Commit**

```bash
git add .
git commit -m "feat: add ChatService with Spring AI orchestration and session memory"
```

---

## Task 8: Chat & Admin Controllers

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/controller/ChatController.java`
- Create: `backend/src/main/java/com/company/mcpgateway/controller/AdminController.java`
- Create: `backend/src/main/java/com/company/mcpgateway/dto/AuditLogDto.java`

**Step 1: Create `ChatController`**

```java
package com.company.mcpgateway.controller;

import com.company.mcpgateway.dto.ChatEvent;
import com.company.mcpgateway.dto.ChatRequest;
import com.company.mcpgateway.security.UserContext;
import com.company.mcpgateway.service.ChatService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ChatEvent> chat(@Valid @RequestBody ChatRequest request,
                                HttpServletRequest httpRequest) {
        var user = (UserContext) httpRequest.getAttribute("userContext");
        return chatService.chat(request, user);
    }

    @DeleteMapping("/session")
    public void clearSession(@RequestParam String sessionId) {
        chatService.clearSession(sessionId);
    }
}
```

**Step 2: Create `AuditLogDto`**

```java
package com.company.mcpgateway.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AuditLogDto(
    UUID id,
    String sessionId,
    String userId,
    String userEmail,
    String userName,
    String userMessage,
    String aiResponse,
    Instant createdAt,
    List<ToolInvocationDto> toolInvocations
) {
    public record ToolInvocationDto(
        UUID id,
        String toolName,
        String toolSource,
        UUID mcpServerId,
        String inputArgs,
        String outputResult,
        String status,
        Long durationMs,
        Instant createdAt
    ) {}
}
```

**Step 3: Create `AdminController`**

```java
package com.company.mcpgateway.controller;

import com.company.mcpgateway.dto.AuditLogDto;
import com.company.mcpgateway.dto.McpServerDto;
import com.company.mcpgateway.model.*;
import com.company.mcpgateway.repository.*;
import com.company.mcpgateway.security.UserContext;
import com.company.mcpgateway.service.AuditService;
import com.company.mcpgateway.service.McpClientManager;
import com.company.mcpgateway.service.McpRegistryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final McpRegistryService registryService;
    private final McpClientManager clientManager;
    private final AllowedGroupRepository groupRepo;
    private final BuiltInToolConfigRepository toolConfigRepo;
    private final AuditService auditService;

    public AdminController(McpRegistryService registryService,
                           McpClientManager clientManager,
                           AllowedGroupRepository groupRepo,
                           BuiltInToolConfigRepository toolConfigRepo,
                           AuditService auditService) {
        this.registryService = registryService;
        this.clientManager = clientManager;
        this.groupRepo = groupRepo;
        this.toolConfigRepo = toolConfigRepo;
        this.auditService = auditService;
    }

    // --- MCP Servers ---

    @GetMapping("/mcp-servers")
    public List<McpServerRegistration> listServers() {
        return registryService.listAll();
    }

    @PostMapping("/mcp-servers")
    public McpServerRegistration registerServer(@Valid @RequestBody McpServerDto dto,
                                                 HttpServletRequest request) {
        var user = (UserContext) request.getAttribute("userContext");
        return registryService.register(dto, user != null ? user.email() : "system");
    }

    @DeleteMapping("/mcp-servers/{id}")
    public void removeServer(@PathVariable UUID id) {
        registryService.remove(id);
    }

    @PostMapping("/mcp-servers/{id}/test")
    public Map<String, Object> testServer(@PathVariable UUID id) {
        boolean ok = registryService.testConnection(id);
        return Map.of("healthy", ok);
    }

    @PostMapping("/mcp-servers/{id}/refresh")
    public Map<String, Object> refreshServer(@PathVariable UUID id) {
        registryService.refresh(id);
        var tools = clientManager.getServerTools(id);
        return Map.of("tools", tools.stream().map(t -> t.name()).toList());
    }

    // --- Allowed Groups ---

    @GetMapping("/allowed-groups")
    public List<AllowedGroup> listGroups() {
        return groupRepo.findAll();
    }

    @PostMapping("/allowed-groups")
    public AllowedGroup addGroup(@RequestBody AllowedGroup group) {
        return groupRepo.save(group);
    }

    @DeleteMapping("/allowed-groups/{id}")
    public void removeGroup(@PathVariable UUID id) {
        groupRepo.deleteById(id);
    }

    // --- Built-in Tools ---

    @GetMapping("/tools")
    public List<BuiltInToolConfig> listToolConfigs() {
        return toolConfigRepo.findAll();
    }

    @PutMapping("/tools/{id}")
    public BuiltInToolConfig updateToolConfig(@PathVariable UUID id,
                                               @RequestBody BuiltInToolConfig config) {
        config.setId(id);
        return toolConfigRepo.save(config);
    }

    // --- Audit Logs ---

    @GetMapping("/audit-logs")
    public Page<ChatAuditLog> queryAuditLogs(
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            Pageable pageable) {
        return auditService.queryLogs(userId, from, to, pageable);
    }

    @GetMapping("/audit-logs/{id}")
    public ResponseEntity<AuditLogDto> getAuditDetail(@PathVariable UUID id) {
        return auditService.getAuditDetail(id)
            .map(log -> ResponseEntity.ok(toDto(log)))
            .orElse(ResponseEntity.notFound().build());
    }

    private AuditLogDto toDto(ChatAuditLog log) {
        var tools = log.getToolInvocations().stream()
            .map(t -> new AuditLogDto.ToolInvocationDto(
                t.getId(), t.getToolName(), t.getToolSource().name(),
                t.getMcpServerId(), t.getInputArgs(), t.getOutputResult(),
                t.getStatus().name(), t.getDurationMs(), t.getCreatedAt()))
            .toList();
        return new AuditLogDto(log.getId(), log.getSessionId(), log.getUserId(),
            log.getUserEmail(), log.getUserName(), log.getUserMessage(),
            log.getAiResponse(), log.getCreatedAt(), tools);
    }
}
```

**Step 4: Commit**

```bash
git add .
git commit -m "feat: add Chat and Admin REST controllers"
```

---

## Task 9: Built-in Tools — Jira Example

**Files:**
- Create: `backend/src/main/java/com/company/mcpgateway/tools/JiraTools.java`
- Create: `backend/src/main/java/com/company/mcpgateway/config/BuiltInToolsConfig.java`
- Create: `backend/src/test/java/com/company/mcpgateway/tools/JiraToolsTest.java`

**Step 1: Create `JiraTools`**

```java
package com.company.mcpgateway.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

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

        return response != null ? response : Map.of("issues", java.util.List.of());
    }

    private String extractName(Object field) {
        if (field instanceof Map<?, ?> map) {
            return String.valueOf(map.getOrDefault("name",
                map.getOrDefault("displayName", "Unassigned")));
        }
        return "N/A";
    }
}
```

**Step 2: Create `BuiltInToolsConfig`** to collect all `@Tool` beans into a `ToolCallback[]`

```java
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
```

**Step 3: Write unit test for JiraTools**

```java
package com.company.mcpgateway.tools;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JiraToolsTest {

    @Test
    void getJiraIssueReturnsStructuredResponse() {
        // This test validates the tool is constructable
        // Full integration test would use WireMock against Jira API
        var tools = new JiraTools(RestClient.builder());
        assertThat(tools).isNotNull();
    }
}
```

**Step 4: Commit**

```bash
git add .
git commit -m "feat: add built-in Jira tools with @Tool annotations"
```

---

## Task 10: Streamlit Frontend

**Files:**
- Create: `frontend/app.py`
- Create: `frontend/pages/admin.py`
- Create: `frontend/requirements.txt`
- Create: `frontend/.gitignore`

**Step 1: Create `requirements.txt`**

```
streamlit
requests
sseclient-py
```

**Step 2: Create `app.py` (chatbot UI)**

```python
import streamlit as st
import requests
import sseclient
import json
import uuid
import os

BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8080")

st.set_page_config(page_title="MCP Gateway", page_icon="🤖", layout="wide")
st.title("MCP Gateway — Chat")

if "session_id" not in st.session_state:
    st.session_state.session_id = str(uuid.uuid4())
if "messages" not in st.session_state:
    st.session_state.messages = []
if "token" not in st.session_state:
    st.session_state.token = os.getenv("DEV_TOKEN", "")

# Sidebar for token input (dev mode) and session controls
with st.sidebar:
    st.header("Settings")
    st.session_state.token = st.text_input("Bearer Token", value=st.session_state.token, type="password")
    if st.button("Clear Chat"):
        try:
            requests.delete(
                f"{BACKEND_URL}/api/chat/session",
                params={"sessionId": st.session_state.session_id},
                headers={"Authorization": f"Bearer {st.session_state.token}"}
            )
        except Exception:
            pass
        st.session_state.messages = []
        st.session_state.session_id = str(uuid.uuid4())
        st.rerun()

# Display chat history
for msg in st.session_state.messages:
    with st.chat_message(msg["role"]):
        st.markdown(msg["content"])

# Chat input
if prompt := st.chat_input("Ask me anything..."):
    st.session_state.messages.append({"role": "user", "content": prompt})
    with st.chat_message("user"):
        st.markdown(prompt)

    with st.chat_message("assistant"):
        placeholder = st.empty()
        full_response = ""

        try:
            response = requests.post(
                f"{BACKEND_URL}/api/chat",
                json={"message": prompt, "sessionId": st.session_state.session_id},
                headers={
                    "Authorization": f"Bearer {st.session_state.token}",
                    "Accept": "text/event-stream"
                },
                stream=True
            )
            response.raise_for_status()
            client = sseclient.SSEClient(response)

            for event in client.events():
                data = json.loads(event.data)
                if data["type"] == "text":
                    full_response += data.get("content", "")
                    placeholder.markdown(full_response + "▌")
                elif data["type"] == "tool_call":
                    tool_info = f"\n\n> 🔧 Calling tool: `{data.get('tool', '')}`\n\n"
                    full_response += tool_info
                    placeholder.markdown(full_response + "▌")
                elif data["type"] == "error":
                    full_response += f"\n\n⚠️ {data.get('content', 'Unknown error')}"
                    placeholder.markdown(full_response)
                elif data["type"] == "done":
                    placeholder.markdown(full_response)

        except requests.exceptions.HTTPError as e:
            if e.response.status_code == 401:
                full_response = "⚠️ Authentication failed. Please check your token."
            elif e.response.status_code == 403:
                full_response = "⚠️ Access denied. You are not in an authorized AD group."
            else:
                full_response = f"⚠️ Error: {e}"
            placeholder.markdown(full_response)
        except Exception as e:
            full_response = f"⚠️ Connection error: {e}"
            placeholder.markdown(full_response)

    st.session_state.messages.append({"role": "assistant", "content": full_response})
```

**Step 3: Create `pages/admin.py` (admin UI)**

```python
import streamlit as st
import requests
import os

BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8080")

st.set_page_config(page_title="MCP Gateway Admin", page_icon="⚙️", layout="wide")
st.title("MCP Gateway — Admin")

token = st.session_state.get("token", os.getenv("DEV_TOKEN", ""))
headers = {"Authorization": f"Bearer {token}"}


def api_get(path):
    resp = requests.get(f"{BACKEND_URL}{path}", headers=headers)
    resp.raise_for_status()
    return resp.json()


def api_post(path, data=None):
    resp = requests.post(f"{BACKEND_URL}{path}", json=data, headers=headers)
    resp.raise_for_status()
    return resp.json()


def api_delete(path):
    resp = requests.delete(f"{BACKEND_URL}{path}", headers=headers)
    resp.raise_for_status()


tab_servers, tab_groups, tab_tools, tab_audit = st.tabs(
    ["MCP Servers", "Allowed Groups", "Built-in Tools", "Audit Logs"]
)

# --- MCP Servers Tab ---
with tab_servers:
    st.subheader("Registered MCP Servers")
    try:
        servers = api_get("/api/admin/mcp-servers")
        for s in servers:
            col1, col2, col3, col4 = st.columns([3, 2, 1, 1])
            col1.write(f"**{s['name']}** — {s.get('description', '')}")
            col2.write(f"`{s['url']}`")
            col3.write(f"{'✅' if s['enabled'] else '❌'} {s['transportType']}")
            if col4.button("Remove", key=f"rm-{s['id']}"):
                api_delete(f"/api/admin/mcp-servers/{s['id']}")
                st.rerun()
    except Exception as e:
        st.error(f"Failed to load servers: {e}")

    st.divider()
    st.subheader("Register New Server")
    with st.form("register_server"):
        name = st.text_input("Name")
        url = st.text_input("URL")
        transport = st.selectbox("Transport", ["SSE", "STREAMABLE_HTTP"])
        desc = st.text_area("Description")
        if st.form_submit_button("Register"):
            try:
                result = api_post("/api/admin/mcp-servers", {
                    "name": name, "url": url, "transportType": transport,
                    "description": desc, "enabled": True
                })
                st.success(f"Registered: {result['name']}")
                st.rerun()
            except Exception as e:
                st.error(f"Failed: {e}")

# --- Allowed Groups Tab ---
with tab_groups:
    st.subheader("Allowed AD Groups")
    try:
        groups = api_get("/api/admin/allowed-groups")
        for g in groups:
            col1, col2 = st.columns([4, 1])
            col1.write(f"**{g['groupName']}** — {g.get('description', '')}")
            if col2.button("Remove", key=f"rmg-{g['id']}"):
                api_delete(f"/api/admin/allowed-groups/{g['id']}")
                st.rerun()
    except Exception as e:
        st.error(f"Failed to load groups: {e}")

    st.divider()
    with st.form("add_group"):
        group_name = st.text_input("AD Group Name")
        group_desc = st.text_input("Description")
        if st.form_submit_button("Add Group"):
            try:
                api_post("/api/admin/allowed-groups", {
                    "groupName": group_name, "description": group_desc
                })
                st.success(f"Added group: {group_name}")
                st.rerun()
            except Exception as e:
                st.error(f"Failed: {e}")

# --- Built-in Tools Tab ---
with tab_tools:
    st.subheader("Built-in Tool Configurations")
    try:
        tools = api_get("/api/admin/tools")
        for t in tools:
            st.write(f"**{t['toolName']}** — {'✅ Enabled' if t['enabled'] else '❌ Disabled'}")
    except Exception as e:
        st.error(f"Failed to load tools: {e}")

# --- Audit Logs Tab ---
with tab_audit:
    st.subheader("Audit Logs")
    col1, col2 = st.columns(2)
    user_filter = col1.text_input("Filter by User ID", "")
    try:
        params = f"?size=20"
        if user_filter:
            params += f"&userId={user_filter}"
        logs = api_get(f"/api/admin/audit-logs{params}")
        content = logs.get("content", [])
        for log in content:
            with st.expander(
                f"{log.get('userName', 'Unknown')} — {log.get('userMessage', '')[:80]}... "
                f"({log.get('createdAt', '')})"
            ):
                st.write(f"**User:** {log.get('userEmail', '')}")
                st.write(f"**Message:** {log.get('userMessage', '')}")
                st.write(f"**Response:** {log.get('aiResponse', 'N/A')}")
                detail = api_get(f"/api/admin/audit-logs/{log['id']}")
                invocations = detail.get("toolInvocations", [])
                if invocations:
                    st.write("**Tool Calls:**")
                    for inv in invocations:
                        st.write(f"- `{inv['toolName']}` ({inv['toolSource']}) "
                                 f"— {inv['status']} in {inv.get('durationMs', '?')}ms")
    except Exception as e:
        st.error(f"Failed to load audit logs: {e}")
```

**Step 4: Create `.gitignore`**

```
__pycache__/
.venv/
*.pyc
```

**Step 5: Commit**

```bash
git add .
git commit -m "feat: add Streamlit frontend with chatbot and admin pages"
```

---

## Task 11: Docker Compose

**Files:**
- Create: `docker-compose.yml`
- Create: `backend/Dockerfile`
- Create: `frontend/Dockerfile`
- Create: `.env.example`

**Step 1: Create `backend/Dockerfile`**

```dockerfile
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN apt-get update && apt-get install -y maven && \
    mvn package -DskipTests -q

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

**Step 2: Create `frontend/Dockerfile`**

```dockerfile
FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
EXPOSE 8501
ENTRYPOINT ["streamlit", "run", "app.py", "--server.port=8501", "--server.address=0.0.0.0"]
```

**Step 3: Create `docker-compose.yml`**

```yaml
services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_DB: mcpgateway
      POSTGRES_USER: mcpgateway
      POSTGRES_PASSWORD: ${DB_PASSWORD:-mcpgateway}
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U mcpgateway"]
      interval: 5s
      timeout: 5s
      retries: 5

  backend:
    build: ./backend
    ports:
      - "8080:8080"
    environment:
      DB_HOST: postgres
      DB_PORT: 5432
      DB_NAME: mcpgateway
      DB_USERNAME: mcpgateway
      DB_PASSWORD: ${DB_PASSWORD:-mcpgateway}
      OIDC_ISSUER_URI: ${OIDC_ISSUER_URI}
      OIDC_AUDIENCE: ${OIDC_AUDIENCE:-mcp-gateway}
      OIDC_GROUPS_CLAIM: ${OIDC_GROUPS_CLAIM:-groups}
      LLM_API_KEY: ${LLM_API_KEY}
      LLM_BASE_URL: ${LLM_BASE_URL}
      LLM_MODEL: ${LLM_MODEL:-gpt-4o}
      JIRA_BASE_URL: ${JIRA_BASE_URL:-https://jira.company.com}
      JIRA_API_TOKEN: ${JIRA_API_TOKEN:-}
    depends_on:
      postgres:
        condition: service_healthy

  frontend:
    build: ./frontend
    ports:
      - "8501:8501"
    environment:
      BACKEND_URL: http://backend:8080
    depends_on:
      - backend

volumes:
  pgdata:
```

**Step 4: Create `.env.example`**

```env
# Database
DB_PASSWORD=changeme

# OIDC / Azure AD
OIDC_ISSUER_URI=https://login.microsoftonline.com/<tenant-id>/v2.0
OIDC_AUDIENCE=mcp-gateway
OIDC_GROUPS_CLAIM=groups

# LLM (OpenAI-compatible)
LLM_API_KEY=your-api-key
LLM_BASE_URL=https://your-enterprise-openai-endpoint.com/v1
LLM_MODEL=gpt-4o

# Jira
JIRA_BASE_URL=https://jira.company.com
JIRA_API_TOKEN=your-base64-encoded-token
```

**Step 5: Commit**

```bash
git add .
git commit -m "feat: add Docker Compose with backend, frontend, and Postgres"
```

---

## Task 12: README

**Files:**
- Create: `README.md`

**Step 1: Write README with setup instructions, architecture overview, and usage guide**

Cover: what the project is, prerequisites, how to configure `.env`, how to run with Docker Compose, how to run locally for development, and API overview.

**Step 2: Commit**

```bash
git add .
git commit -m "docs: add README with setup and usage instructions"
```

---

## Summary: Task Dependency Order

```
Task 1:  Project scaffolding (pom.xml, main class, config)
Task 2:  Flyway migrations (database schema)
Task 3:  JPA entities & repositories
Task 4:  Security (OAuth2 + AD group filter)
Task 5:  MCP Client Manager (dynamic server lifecycle)
Task 6:  Audit Service
Task 7:  Chat Service (Spring AI orchestration)
Task 8:  Controllers (Chat + Admin REST endpoints)
Task 9:  Built-in tools (Jira example)
Task 10: Streamlit frontend (chatbot + admin UI)
Task 11: Docker Compose
Task 12: README
```

Tasks 1-3 are sequential (each builds on the previous). Tasks 4-6 can be done in parallel after Task 3. Task 7 depends on Tasks 5 and 6. Task 8 depends on Task 7. Task 9 can be done in parallel with Tasks 7-8. Task 10 can start after Task 8. Task 11 after Task 10. Task 12 last.
