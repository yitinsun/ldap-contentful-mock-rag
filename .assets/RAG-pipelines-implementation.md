# RAG Pipelines Guide

Implementing a Retrieval-Augmented Generation (RAG) pipeline for enterprise user-management workflows requires harmonizing structured database operational state, directory identity/RBAC structures, and unstructured knowledge base documentation.

Here is a complete architectural framework and step-by-step implementation guide. The code samples target Java 21.

---

## Architectural Overview

In enterprise user management, queries (e.g., *"Why can't user `jdoe` access the Sales Dashboard?"*) require grounding across three disparate data layers:

1. **PostgreSQL (System of Record - Operational State):** User table, login logs, transactional status, app subscriptions.
2. **LDAP / Active Directory (Identity & Access):** Organizational hierarchy, group memberships, OU paths, assigned enterprise roles.
3. **Contentful (Headless CMS - Policy Documentation):** Standard Operating Procedures (SOPs), access request workflows, RBAC policy guides, compliance rules.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        Heterogeneous Data Ingestion                     │
├───────────────────┬────────────────────────────┬────────────────────────┤
│ PostgreSQL (DB)   │ LDAP / Active Directory    │ Contentful CMS         │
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
| LDAP | `com.unboundid:unboundid-ldapsdk` |
| Contentful Delivery API | `com.contentful.java:java-sdk` |
| Embeddings and chat | `com.openai:openai-java` |
| Cross-encoder rerank | `dev.langchain4j:langchain4j-onnx-scoring` |
| JSONB metadata | `com.fasterxml.jackson.core:jackson-databind` |

The reranker loads the ONNX export of `cross-encoder/ms-marco-MiniLM-L-6-v2` (`Xenova/ms-marco-MiniLM-L-6-v2`: `onnx/model_quantized.onnx` and `tokenizer.json`). Load only model files you trust. ONNX Runtime parses them with native code.

---

## Step 1: Heterogeneous Data Ingestion & Metadata Structuring

The foundation of enterprise RAG accuracy lies in turning raw heterogeneous records into **contextualized text documents** equipped with rich metadata filtering tags (such as `department`, `source`, and `data_type`).

```java
import java.util.Map;

public record KnowledgeDocument(String pageContent, Map<String, String> metadata) {}
```

### 1. PostgreSQL Connector

Transform user account states and audit logs into structured textual summaries.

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

### 2. LDAP Directory Connector

Sync group hierarchies, manager relationships, and security groups. Active Directory accepts the same `DOMAIN\svc_rag` principal on a simple bind.

```java
import com.unboundid.ldap.sdk.LDAPConnection;
import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldap.sdk.SearchScope;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class LdapDirectoryContext {
    private LdapDirectoryContext() {}

    public static List<KnowledgeDocument> fetchLdapDirectoryContext() throws LDAPException {
        var documents = new ArrayList<KnowledgeDocument>();
        try (var conn = new LDAPConnection(
                "corp.example.com", 389, "DOMAIN\\svc_rag", "SecretPassword")) {
            var result = conn.search(
                    "dc=corp,dc=example,dc=com",
                    SearchScope.SUB,
                    "(objectClass=person)",
                    "sAMAccountName", "memberOf", "department", "title");
            for (var entry : result.getSearchEntries()) {
                var username = Objects.toString(entry.getAttributeValue("sAMAccountName"), "");
                var groups = new ArrayList<String>();
                var memberOf = entry.getAttribute("memberOf");
                if (memberOf != null) {
                    for (var dn : memberOf.getValues()) {
                        groups.add(dn.split(",", 2)[0].replaceFirst("(?i)^CN=", ""));
                    }
                }
                var dept = entry.hasAttribute("department")
                        ? entry.getAttributeValue("department")
                        : "General";
                var title = Objects.toString(entry.getAttributeValue("title"), "");
                var textContent = """
                        LDAP Identity: %s. Department: %s. Title: %s. \
                        Assigned LDAP Security Groups: %s.\
                        """.formatted(username, dept, title, String.join(", ", groups));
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

### 3. Contentful CMS Policy Connector

Extract published SOPs, access tier policies, and approval guidelines.

```java
import com.contentful.java.cda.CDAClient;
import com.contentful.java.cda.CDAEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ContentfulPolicyDocs {
    private ContentfulPolicyDocs() {}

    public static List<KnowledgeDocument> fetchContentfulPolicyDocs() {
        var client = CDAClient.builder()
                .setSpace("SPACE_ID")
                .setToken("DELIVERY_API_TOKEN")
                .build();
        var entries = client.fetch(CDAEntry.class)
                .withContentType("accessPolicy")
                .all();

        var documents = new ArrayList<KnowledgeDocument>();
        for (var resource : entries.items()) {
            var item = (CDAEntry) resource;
            var title = Objects.toString(item.getField("title"), "");
            Object bodyField = item.getField("body"); // Rich text or Markdown
            var policyBody = bodyField instanceof CharSequence text
                    ? text.toString()
                    : String.valueOf(bodyField);
            var deptTarget = Objects.toString(item.getField("department_scope"), "Global");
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
        return List.copyOf(documents);
    }
}
```

---

## Step 2: Vector Storage & Hybrid Indexing in PostgreSQL (`pgvector`)

Store embeddings alongside metadata directly in PostgreSQL using `pgvector` to allow hybrid vector-similarity and SQL metadata filtering.

### Database Schema Setup

```sql
-- Enable vector extension
CREATE EXTENSION IF NOT EXISTS vector;

-- Create unified knowledge store table
CREATE TABLE enterprise_knowledge_vectors (
    id BIGSERIAL PRIMARY KEY,
    content TEXT NOT NULL,
    metadata JSONB NOT NULL,
    embedding VECTOR(1536) -- Matching OpenAI text-embedding-3-small dimension
);

-- HNSW index for high-performance vector search
CREATE INDEX ON enterprise_knowledge_vectors
USING hnsw (embedding vector_cosine_ops)
WITH (m = 16, ef_construction = 64);

-- JSONB index for exact metadata filtering (e.g., source, department)
CREATE INDEX idx_knowledge_metadata ON enterprise_knowledge_vectors USING gin (metadata);
```

---

## Step 3: Hybrid Retrieval & Re-Ranking Engine

Vector similarity alone often suffers in user management when precise identifier matches (e.g., user IDs or policy names) are required. A **hybrid search** (vector similarity plus metadata and role filters) followed by **Cross-Encoder Re-Ranking** produces optimal precision.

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

Pass the retrieved, multi-source context to the LLM with strict grounding constraints.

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

## Real-World Example Query Execution

**Input Query:**

> *"Why was Jane Doe (`jdoe@example.com`) denied access to the Finance Reporting Tool, and what steps are needed to enable it?"*

### Execution Flow:

1. **Retrieved PostgreSQL Context:** `User jdoe@example.com status: Active. App Access: Basic CRM (Level 1).`
2. **Retrieved LDAP Context:** `User jdoe@example.com in Department: Marketing. MemberOf: SG-Marketing-Users.`
3. **Retrieved Contentful Policy:** `Finance Reporting Tool Access Policy: Requires user to belong to LDAP group 'SG-Finance-Read' OR obtain VP-Finance sign-off if in a non-finance department.`
4. **LLM Synthesis Output:**
> "Jane Doe was denied access because she belongs to the **Marketing** department and is currently only in the `SG-Marketing-Users` LDAP group.
> According to the Contentful Access Policy, non-finance users require explicit membership in the `SG-Finance-Read` LDAP group or approval from the VP of Finance before their PostgreSQL application access level can be upgraded."

---

## Key Enterprise Best Practices

1. **Role-Based Access Control (RBAC) at Retrieval Level:** Never return retrieved documents to the LLM that the querying administrator does not have LDAP authorization to view. Inject security filtering clauses into the database `WHERE` queries.
2. **Scheduled vs. Event-Driven CDC Ingestion:** Use **Change Data Capture (CDC)** (e.g., Debezium for PostgreSQL or Webhooks for Contentful) to sync vectors in real time whenever an SOP changes or a user is deactivated.
3. **Data Provenance Attributions:** Always instruct the LLM to output source citations (for example `[POSTGRESQL | Type: user_status]`) so admins can audit the reasoning.
