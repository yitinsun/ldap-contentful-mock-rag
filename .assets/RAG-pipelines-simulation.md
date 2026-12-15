# RAG Pipelines Simulation

This is the Java 21 pipeline from [RAG-pipelines-implementation.md](RAG-pipelines-implementation.md), with LDAP and Contentful replaced by MySQL 8. PostgreSQL remains the operational system of record and the `pgvector` index. Metadata `source` values stay `ldap` and `contentful`, so retrieval filters and citations do not change.

The simulation is loaded on this machine.

| Logical source | Engine | Where |
|---|---|---|
| Operational state and vectors | PostgreSQL 17.12 + pgvector 1.0.0 | `localhost:5432`, database `enterprise_db`, user `admin`, password `secret` |
| LDAP / Active Directory | MySQL 8.0.46 | `localhost:3307`, database `ldap_directory`, user `sim`, password `secret` |
| Contentful | MySQL 8.0.46 | `localhost:3307`, database `contentful_cms`, user `sim`, password `secret` |

MySQL listens on **3307** because the Windows `MySQL80` service already owns port 3306. The simulation container is `rag-mysql-sim` (`mysql:8.0`). PostgreSQL is the existing `postgres-pgvector` container. `admin` is a login on that server for this simulation. The container superuser password is separate and is not used by the samples below.

```powershell
docker start rag-mysql-sim
docker start postgres-pgvector
```

---

## Architectural Overview

Queries such as *"Why can't user `jdoe` access the Sales Dashboard?"* still ground across three layers. The directory and the policy CMS are MySQL schemas that follow the shape of those systems.

1. **PostgreSQL (system of record):** `users` and `app_permissions`, plus `enterprise_knowledge_vectors`.
2. **MySQL `ldap_directory` (LDAP simulation):** organizational units, people, security groups, and `memberOf` rows.
3. **MySQL `contentful_cms` (Contentful simulation):** content types and published entries. `published = 1` stands in for the Delivery API.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        Heterogeneous Data Ingestion                     │
├───────────────────┬────────────────────────────┬────────────────────────┤
│ PostgreSQL (DB)   │ MySQL 8 LDAP simulation    │ MySQL 8 CMS simulation │
│ • User Activity   │ • Organizational Units     │ • Access Policy SOPs   │
│ • Account Status  │ • Group & Role Memberships │ • Onboarding Guides    │
└─────────┬─────────┴──────────────┬─────────────┴───────────┬────────────┘
          │                        │                         │
          ▼                        ▼                         ▼
┌─────────────────────────────────────────────────────────────────────────┐
│              Unified Indexing Pipeline (Chunking & Embedding)           │
│  - Document Structuring & Metadata Tagging (Tenant, Department, Role)   │
│  - Vector Generation (pgvector / Dense Embedding Model)                 │
└──────────────────────────────────┬──────────────────────────────────────┘
                                   │
                                   ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                  Query Engine & Multi-Stage Retrieval                   │
│  - hybridSearch() = Vector Similarity + Metadata / Role-Based Filter    │
│  - Cohere / Cross-Encoder Re-Ranking                                    │
└──────────────────────────────────┬──────────────────────────────────────┘
                                   │
                                   ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                        LLM Synthesis & Generation                       │
│  - System Prompt + Grounded Context Injection                           │
└─────────────────────────────────────────────────────────────────────────┘

```

### Libraries

| Concern | Artifact |
|---|---|
| PostgreSQL JDBC | `org.postgresql:postgresql` |
| MySQL 8 JDBC | `com.mysql:mysql-connector-j` |
| Embeddings and chat | `com.openai:openai-java` |
| Cross-encoder rerank | `dev.langchain4j:langchain4j-onnx-scoring` |
| JSONB metadata | `com.fasterxml.jackson.core:jackson-databind` |

UnboundID and the Contentful Java SDK are not used. The reranker is unchanged: the ONNX export of `cross-encoder/ms-marco-MiniLM-L-6-v2` (`Xenova/ms-marco-MiniLM-L-6-v2`: `onnx/model_quantized.onnx` and `tokenizer.json`). Load only model files you trust.

---

## Step 1: Heterogeneous Data Ingestion & Metadata Structuring

Records from all three databases become `KnowledgeDocument` values. Tag `source`, `department`, and `data_type` the same way as the live connectors.

```java
import java.util.Map;

public record KnowledgeDocument(String pageContent, Map<String, String> metadata) {}
```

### MySQL schemas

`ldap_directory` simulates a directory. `group_membership` is `memberOf`. `contentful_cms.entries` simulates Delivery API entries; only `published = 1` rows are visible to the connector.

```sql
-- database ldap_directory
CREATE TABLE organizational_units (
  dn VARCHAR(512) PRIMARY KEY,
  ou_name VARCHAR(128) NOT NULL
);

CREATE TABLE persons (
  sam_account_name VARCHAR(64) PRIMARY KEY,
  email VARCHAR(255) NOT NULL,
  department VARCHAR(128) NOT NULL DEFAULT 'General',
  title VARCHAR(128) NOT NULL DEFAULT '',
  ou_dn VARCHAR(512) NULL,
  CONSTRAINT fk_person_ou FOREIGN KEY (ou_dn) REFERENCES organizational_units (dn)
);

CREATE TABLE security_groups (
  cn VARCHAR(128) PRIMARY KEY,
  dn VARCHAR(512) NOT NULL
);

CREATE TABLE group_membership (
  sam_account_name VARCHAR(64) NOT NULL,
  group_cn VARCHAR(128) NOT NULL,
  PRIMARY KEY (sam_account_name, group_cn),
  CONSTRAINT fk_member_person FOREIGN KEY (sam_account_name) REFERENCES persons (sam_account_name),
  CONSTRAINT fk_member_group FOREIGN KEY (group_cn) REFERENCES security_groups (cn)
);

-- database contentful_cms
CREATE TABLE content_types (
  id VARCHAR(64) PRIMARY KEY,
  name VARCHAR(128) NOT NULL
);

CREATE TABLE entries (
  id VARCHAR(64) PRIMARY KEY,
  content_type VARCHAR(64) NOT NULL,
  title VARCHAR(255) NOT NULL,
  body TEXT NOT NULL,
  department_scope VARCHAR(128) NOT NULL DEFAULT 'Global',
  published TINYINT(1) NOT NULL DEFAULT 1,
  CONSTRAINT fk_entry_type FOREIGN KEY (content_type) REFERENCES content_types (id)
);
```

Seed already applied:

| Database | Rows |
|---|---|
| `ldap_directory.persons` | `jdoe` (Marketing, `SG-Marketing-Users`), `asmith` (Finance, `SG-Finance-Read`) |
| `contentful_cms.entries` | Finance Reporting Tool policy, Sales Dashboard policy, access-request onboarding guide |
| `enterprise_db.users` | `jdoe@example.com` Active, app `Basic CRM` / `Level 1`; `asmith@example.com` Active, app `Finance Reporting Tool` / `Read` |

`jdoe` is not in `SG-Finance-Read`. That is the denial case in the example at the bottom.

### 1. PostgreSQL Connector

```java
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PostgresUserContext {
    private PostgresUserContext() {}

    public static List<KnowledgeDocument> fetchPostgresUserContext() throws SQLException {
        var documents = new ArrayList<KnowledgeDocument>();
        try (var conn = DriverManager.getConnection(
                    "jdbc:postgresql://localhost:5432/enterprise_db", "admin", "secret");
                var statement = conn.prepareStatement("""
                        SELECT u.user_id, u.email, u.status, u.last_login, a.app_name, a.access_level
                        FROM users u
                        LEFT JOIN app_permissions a ON u.user_id = a.user_id
                        """);
                var rows = statement.executeQuery()) {
            while (rows.next()) {
                var userId = rows.getString("user_id");
                var email = rows.getString("email");
                var status = rows.getString("status");
                var lastLogin = rows.getString("last_login");
                var appName = rows.getString("app_name");
                var accessLevel = rows.getString("access_level");
                var textContent = """
                        User Profile: %s (ID: %s). Account Status: %s. Last Active: %s. \
                        App Access: Granted access to %s with level '%s'.\
                        """.formatted(email, userId, status, lastLogin, appName, accessLevel);
                documents.add(new KnowledgeDocument(
                        textContent,
                        Map.of(
                                "source", "postgresql",
                                "user_id", Objects.toString(userId, ""),
                                "data_type", "user_status")));
            }
        }
        return List.copyOf(documents);
    }
}
```

### 2. LDAP simulation connector

Read people, OU, and group CNs from MySQL. The page text still describes an LDAP identity, and `source` stays `ldap`.

```java
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class SimulatedLdapDirectory {
    private static final String URL =
            "jdbc:mysql://localhost:3307/ldap_directory?sslMode=DISABLED&allowPublicKeyRetrieval=true";

    private SimulatedLdapDirectory() {}

    public static List<KnowledgeDocument> fetchLdapDirectoryContext() throws SQLException {
        var documents = new ArrayList<KnowledgeDocument>();
        try (var conn = DriverManager.getConnection(URL, "sim", "secret");
                var statement = conn.prepareStatement("""
                        SELECT p.sam_account_name,
                               p.email,
                               p.department,
                               COALESCE(ou.ou_name, '') AS ou_name,
                               p.title,
                               GROUP_CONCAT(m.group_cn ORDER BY m.group_cn SEPARATOR ', ') AS groups
                        FROM persons p
                        LEFT JOIN organizational_units ou ON ou.dn = p.ou_dn
                        LEFT JOIN group_membership m ON m.sam_account_name = p.sam_account_name
                        GROUP BY p.sam_account_name, p.email, p.department, ou.ou_name, p.title
                        """);
                var rows = statement.executeQuery()) {
            while (rows.next()) {
                var username = rows.getString("sam_account_name");
                var email = rows.getString("email");
                var dept = rows.getString("department");
                var ouName = rows.getString("ou_name");
                var title = rows.getString("title");
                var groups = Objects.toString(rows.getString("groups"), "");
                var textContent = """
                        LDAP Identity: %s (%s). Department: %s. OU: %s. Title: %s. \
                        Assigned LDAP Security Groups: %s.\
                        """.formatted(username, email, dept, ouName, title, groups);
                documents.add(new KnowledgeDocument(
                        textContent,
                        Map.of(
                                "source", "ldap",
                                "username", username,
                                "department", dept,
                                "data_type", "directory_identity")));
            }
        }
        return List.copyOf(documents);
    }
}
```

### 3. Contentful simulation connector

Published `accessPolicy` entries stand in for `CDAClient.fetch(CDAEntry.class).withContentType("accessPolicy")`. Drafts (`published = 0`) stay out of the index. `source` stays `contentful`.

```java
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class SimulatedContentfulPolicies {
    private static final String URL =
            "jdbc:mysql://localhost:3307/contentful_cms?sslMode=DISABLED&allowPublicKeyRetrieval=true";

    private SimulatedContentfulPolicies() {}

    public static List<KnowledgeDocument> fetchContentfulPolicyDocs() throws SQLException {
        var documents = new ArrayList<KnowledgeDocument>();
        try (var conn = DriverManager.getConnection(URL, "sim", "secret");
                var statement = conn.prepareStatement("""
                        SELECT title, body, department_scope
                        FROM entries
                        WHERE content_type = 'accessPolicy' AND published = 1
                        """);
                var rows = statement.executeQuery()) {
            while (rows.next()) {
                var title = rows.getString("title");
                var policyBody = rows.getString("body");
                var deptTarget = rows.getString("department_scope");
                var textContent = "Policy Document: %s%nScope: %s%nContent: %s"
                        .formatted(title, deptTarget, policyBody);
                documents.add(new KnowledgeDocument(
                        textContent,
                        Map.of(
                                "source", "contentful",
                                "title", title,
                                "department", deptTarget,
                                "data_type", "access_policy")));
            }
        }
        return List.copyOf(documents);
    }
}
```

---

## Step 2: Vector Storage & Hybrid Indexing in PostgreSQL (`pgvector`)

Embeddings still land in PostgreSQL. MySQL 8 has no `pgvector` equivalent in this simulation. `enterprise_db` already has the extension and this table.

```sql
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE enterprise_knowledge_vectors (
    id BIGSERIAL PRIMARY KEY,
    content TEXT NOT NULL,
    metadata JSONB NOT NULL,
    embedding VECTOR(1536) -- Matching OpenAI text-embedding-3-small dimension
);

CREATE INDEX ON enterprise_knowledge_vectors
USING hnsw (embedding vector_cosine_ops)
WITH (m = 16, ef_construction = 64);

CREATE INDEX idx_knowledge_metadata ON enterprise_knowledge_vectors USING gin (metadata);
```

---

## Step 3: Hybrid Retrieval & Re-Ranking Engine

Retrieval is unchanged. It searches `enterprise_knowledge_vectors` in PostgreSQL. Department and role filters read JSONB produced by the connectors above, including documents whose `source` is `ldap` or `contentful`.

```java
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.embeddings.EmbeddingCreateParams;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.scoring.onnx.OnnxScoringModel;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class HybridRetrieval {
    public record RetrievedDocument(
            String content,
            Map<String, String> metadata,
            double score,
            double rerankScore) {}

    private static final OpenAIClient CLIENT = OpenAIOkHttpClient.builder()
            .apiKey("your-openai-key")
            .build();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final OnnxScoringModel RERANKER = new OnnxScoringModel(
            "models/ms-marco-MiniLM-L-6-v2/model_quantized.onnx",
            "models/ms-marco-MiniLM-L-6-v2/tokenizer.json");

    private HybridRetrieval() {}

    public static List<Float> generateEmbedding(String text) {
        var response = CLIENT.embeddings().create(EmbeddingCreateParams.builder()
                .model("text-embedding-3-small")
                .input(text)
                .build());
        return response.data().getFirst().embedding();
    }

    public static List<RetrievedDocument> hybridRetrieval(String query, String targetDept, int topK)
            throws SQLException {
        var queryVector = toVectorLiteral(generateEmbedding(query));
        var hits = new ArrayList<RetrievedDocument>();

        try (var conn = DriverManager.getConnection(
                    "jdbc:postgresql://localhost:5432/enterprise_db", "admin", "secret");
                var statement = conn.prepareStatement("""
                        SELECT content,
                               metadata::text AS metadata,
                               (1 - (embedding <=> ?::vector)) AS similarity
                        FROM enterprise_knowledge_vectors
                        WHERE (?::text IS NULL OR metadata->>'department' = ?)
                        ORDER BY embedding <=> ?::vector
                        LIMIT ?
                        """)) {
            statement.setString(1, queryVector);
            statement.setString(2, targetDept);
            statement.setString(3, targetDept);
            statement.setString(4, queryVector);
            statement.setInt(5, topK);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    hits.add(new RetrievedDocument(
                            rows.getString("content"),
                            readMetadata(rows.getString("metadata")),
                            rows.getDouble("similarity"),
                            0.0));
                }
            }
        }

        if (hits.isEmpty()) {
            return List.of();
        }

        var segments = hits.stream().map(hit -> TextSegment.from(hit.content())).toList();
        var scores = RERANKER.scoreAll(segments, query).content();
        var reranked = new ArrayList<RetrievedDocument>(hits.size());
        for (var i = 0; i < hits.size(); i++) {
            var hit = hits.get(i);
            reranked.add(new RetrievedDocument(
                    hit.content(), hit.metadata(), hit.score(), scores.get(i)));
        }
        return reranked.stream()
                .sorted(Comparator.comparingDouble(RetrievedDocument::rerankScore).reversed())
                .limit(3)
                .toList();
    }

    public static List<RetrievedDocument> hybridRetrieval(String query) throws SQLException {
        return hybridRetrieval(query, null, 10);
    }

    public static OpenAIClient client() {
        return CLIENT;
    }

    private static Map<String, String> readMetadata(String metadataJson) {
        try {
            return JSON.readValue(metadataJson, new TypeReference<>() {});
        } catch (Exception ex) {
            throw new IllegalStateException("Unreadable knowledge metadata", ex);
        }
    }

    private static String toVectorLiteral(List<Float> embedding) {
        return embedding.stream()
                .map(Float::toString)
                .collect(Collectors.joining(",", "[", "]"));
    }
}
```

---

## Step 4: LLM Context Synthesis & Generation

The prompt still names PostgreSQL, LDAP, and Contentful. Those are the logical sources. The directory and policy sentences were read from MySQL before they were embedded.

```java
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import java.sql.SQLException;
import java.util.Locale;
import java.util.stream.Collectors;

public final class UserManagementAnswers {
    private UserManagementAnswers() {}

    public static String answerUserManagementQuery(String userQuery, String departmentFilter)
            throws SQLException {
        var contextDocs = HybridRetrieval.hybridRetrieval(userQuery, departmentFilter, 10);
        var formattedContext = contextDocs.stream()
                .map(doc -> "[%s | Type: %s]%n%s".formatted(
                        doc.metadata().get("source").toUpperCase(Locale.ROOT),
                        doc.metadata().get("data_type"),
                        doc.content()))
                .collect(Collectors.joining("\n\n---\n\n"));

        var systemPrompt = """
                You are an Enterprise User Access & Identity Assistant.
                Your task is to answer admin questions accurately based ONLY on the provided context retrieved from PostgreSQL, LDAP, and Contentful.

                GUIDELINES:
                1. If the information is missing or contradictory, state clearly what data is missing.
                2. Cross-reference identity data (LDAP) with app status (PostgreSQL) and company SOPs (Contentful).
                3. Do not assume or invent permissions not explicitly stated in the context.
                4. Cite the context tag for each claim, for example [POSTGRESQL | Type: user_status].""";
        var userPrompt = """
                Context:
                %s

                Question: %s

                Answer:\
                """.formatted(formattedContext, userQuery);

        var completion = HybridRetrieval.client().chat().completions().create(
                ChatCompletionCreateParams.builder()
                        .model("gpt-4o")
                        .temperature(0)
                        .addSystemMessage(systemPrompt)
                        .addUserMessage(userPrompt)
                        .build());
        return completion.choices().getFirst().message().content().orElse("");
    }

    public static String answerUserManagementQuery(String userQuery) throws SQLException {
        return answerUserManagementQuery(userQuery, null);
    }
}
```

---

## Example Query Against the Loaded Rows

**Input Query:**

> *"Why was Jane Doe (`jdoe@example.com`) denied access to the Finance Reporting Tool, and what steps are needed to enable it?"*

Loaded facts the connectors turn into documents:

1. **PostgreSQL:** `jdoe@example.com` is Active and has `Basic CRM` at `Level 1`. There is no Finance Reporting Tool grant.
2. **LDAP simulation:** `jdoe` is in Marketing, OU Marketing, group `SG-Marketing-Users` only.
3. **Contentful simulation:** Finance Reporting Tool Access Policy requires `SG-Finance-Read` or VP-Finance sign-off for a non-finance department.
4. **LLM synthesis:** Jane was denied because she is in Marketing and lacks `SG-Finance-Read`. The policy requires that group, or VP-Finance approval, before PostgreSQL access can be raised.

Check the rows without the model:

```sql
-- MySQL ldap_directory
SELECT p.sam_account_name, p.email, p.department,
       GROUP_CONCAT(m.group_cn ORDER BY m.group_cn) AS groups
FROM persons p
LEFT JOIN group_membership m ON m.sam_account_name = p.sam_account_name
WHERE p.sam_account_name = 'jdoe'
GROUP BY p.sam_account_name, p.email, p.department;

-- MySQL contentful_cms
SELECT title, department_scope
FROM entries
WHERE content_type = 'accessPolicy' AND published = 1;

-- PostgreSQL enterprise_db
SELECT u.email, u.status, a.app_name, a.access_level
FROM users u
LEFT JOIN app_permissions a ON u.user_id = a.user_id
WHERE u.email = 'jdoe@example.com';
```

---

## Simulation Notes

1. **RBAC still belongs on the vector query.** The directory is a MySQL table, and that does not make every embedded document safe to send to the model. Keep the administrator's allowed groups in the `WHERE` clause against `metadata`.
2. **Sync from MySQL instead of LDAP and Contentful webhooks.** Poll `persons`, `group_membership`, and `entries`, or stream the MySQL binlog (Debezium's MySQL connector). Re-embed a person when membership changes and an entry when `published` or `body` changes.
3. **Citations stay on the logical source.** Ask the model for tags such as `[LDAP | Type: directory_identity]` and `[CONTENTFUL | Type: access_policy]` even though both sentences were read with JDBC.
