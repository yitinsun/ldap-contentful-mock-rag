package com.agenticai.accessrag.rag;

import com.agenticai.accessrag.recordstore.RecordStoreService;
import com.agenticai.accessrag.recordstore.Records;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class RagPipelineService {

    public record IndexReport(int chunks, int postgresql, int ldap, int contentful) {}

    private final RecordStoreService records;
    private final VectorStore vectorStore;
    private final TokenTextSplitter splitter = TokenTextSplitter.builder()
            .withChunkSize(500)
            .withMinChunkSizeChars(1)
            .withKeepSeparator(true)
            .build();

    public RagPipelineService(RecordStoreService records, VectorStore vectorStore) {
        this.records = records;
        this.vectorStore = vectorStore;
    }

    public IndexReport indexStoredRecords() {
        int postgresql = replace("postgresql", postgresDocuments(records.listUsers(), records.listPersons()));
        int ldap = replace("ldap", ldapDocuments(records.listPersons()));
        int contentful = replace("contentful", policyDocuments(records.listPublishedAccessPolicies()));
        return new IndexReport(postgresql + ldap + contentful, postgresql, ldap, contentful);
    }

    int replace(String source, List<Document> documents) {
        vectorStore.delete(new FilterExpressionBuilder().eq("source", source).build());
        if (documents.isEmpty()) {
            return 0;
        }
        List<Document> chunks = splitter.apply(documents);
        if (chunks.isEmpty()) {
            return 0;
        }
        vectorStore.add(chunks);
        return chunks.size();
    }

    static List<Document> postgresDocuments(List<Records.UserAccess> rows) {
        return postgresDocuments(rows, List.of());
    }

    static List<Document> postgresDocuments(List<Records.UserAccess> rows, List<Records.DirectoryPerson> people) {
        Map<String, String> departmentByEmail = new HashMap<>();
        for (Records.DirectoryPerson person : people) {
            if (person.email() != null && person.department() != null && !person.department().isBlank()) {
                departmentByEmail.put(person.email().toLowerCase(Locale.ROOT), person.department());
            }
        }
        List<Document> documents = new ArrayList<>();
        for (Records.UserAccess row : rows) {
            String text = """
                    User Profile: %s (ID: %s). Account Status: %s. Last Active: %s. \
                    App Access: Granted access to %s with level '%s'.\
                    """.formatted(row.email(), row.userId(), row.status(), row.lastLogin(), row.appName(), row.accessLevel());
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("source", "postgresql");
            metadata.put("user_id", Long.toString(row.userId()));
            metadata.put("data_type", "user_status");
            if (row.email() != null) {
                String department = departmentByEmail.get(row.email().toLowerCase(Locale.ROOT));
                if (department != null) {
                    metadata.put("department", department);
                }
            }
            documents.add(new Document(text, metadata));
        }
        return documents;
    }

    static List<Document> ldapDocuments(List<Records.DirectoryPerson> people) {
        List<Document> documents = new ArrayList<>();
        for (Records.DirectoryPerson person : people) {
            String groups = String.join(", ", person.groups());
            String text = """
                    LDAP Identity: %s (%s). Department: %s. OU: %s. Title: %s. \
                    Assigned LDAP Security Groups: %s.\
                    """.formatted(
                    person.samAccountName(), person.email(), person.department(),
                    person.ouName(), person.title(), groups);
            documents.add(new Document(text, Map.of(
                    "source", "ldap",
                    "username", person.samAccountName(),
                    "department", person.department(),
                    "data_type", "directory_identity")));
        }
        return documents;
    }

    static List<Document> policyDocuments(List<Records.CmsEntry> entries) {
        List<Document> documents = new ArrayList<>();
        for (Records.CmsEntry entry : entries) {
            String text = "Policy Document: %s%nScope: %s%nContent: %s"
                    .formatted(entry.title(), entry.departmentScope(), entry.body());
            documents.add(new Document(text, Map.of(
                    "source", "contentful",
                    "title", entry.title(),
                    "department", entry.departmentScope(),
                    "data_type", "access_policy")));
        }
        return documents;
    }
}
