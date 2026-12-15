package com.agenticai.accessrag.rag;

import com.agenticai.accessrag.recordstore.RecordStoreService;
import com.agenticai.accessrag.recordstore.Records;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagPipelineServiceTest {

    @Test
    void formatsTheThreeSourceTexts() {
        List<Records.DirectoryPerson> directory = List.of(
                new Records.DirectoryPerson("jdoe", "jdoe@example.com", "Marketing", "Specialist", "Marketing",
                        List.of("SG-Marketing-Users")));
        List<Document> users = RagPipelineService.postgresDocuments(List.of(
                new Records.UserAccess(42L, "jdoe@example.com", "Active", null, "Basic CRM", "Level 1")), directory);
        List<Document> people = RagPipelineService.ldapDocuments(directory);
        List<Document> policies = RagPipelineService.policyDocuments(List.of(
                new Records.CmsEntry("p1", "accessPolicy", "Finance Policy", "Need SG-Finance-Read", "Global", true)));

        assertThat(users.getFirst().getText()).contains("jdoe@example.com").contains("Basic CRM");
        assertThat(users.getFirst().getMetadata()).containsEntry("source", "postgresql")
                .containsEntry("department", "Marketing");
        assertThat(people.getFirst().getText()).contains("SG-Marketing-Users");
        assertThat(people.getFirst().getMetadata()).containsEntry("department", "Marketing");
        assertThat(policies.getFirst().getText()).contains("Finance Policy");
        assertThat(policies.getFirst().getMetadata()).containsEntry("data_type", "access_policy");
    }

    @Test
    void indexesEachSourceAndCountsChunks() {
        RecordStoreService records = mock(RecordStoreService.class);
        VectorStore vectorStore = mock(VectorStore.class);
        when(records.listUsers()).thenReturn(List.of(
                new Records.UserAccess(42L, "jdoe@example.com", "Active", null, "Basic CRM", "Level 1")));
        when(records.listPersons()).thenReturn(List.of());
        when(records.listPublishedAccessPolicies()).thenReturn(List.of(
                new Records.CmsEntry("p1", "accessPolicy", "Finance Policy", "Need the finance group.", "Global", true)));

        RagPipelineService.IndexReport report = new RagPipelineService(records, vectorStore).indexStoredRecords();

        assertThat(report.postgresql()).isEqualTo(1);
        assertThat(report.ldap()).isZero();
        assertThat(report.contentful()).isEqualTo(1);
        assertThat(report.chunks()).isEqualTo(2);
        verify(vectorStore, times(2)).add(anyList());
    }
}
