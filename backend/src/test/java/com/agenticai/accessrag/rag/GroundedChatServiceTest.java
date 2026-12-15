package com.agenticai.accessrag.rag;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GroundedChatServiceTest {

    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec responseSpec;
    private VectorStore vectorStore;
    private GroundedChatService service;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        responseSpec = mock(ChatClient.CallResponseSpec.class);
        vectorStore = mock(VectorStore.class);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("Jane lacks SG-Finance-Read.");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                new Document("Jane is in Marketing.", Map.of("source", "ldap", "data_type", "directory_identity"))));
        service = new GroundedChatService(chatClient, vectorStore);
    }

    @Test
    void rejectsABlankQuestion() {
        assertThatThrownBy(() -> service.answer("  ", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(GroundedChatService.MESSAGE_REQUIRED);
    }

    @Test
    void citesTheRetrievedSourceTag() {
        GroundedChatService.Answer answer = service.answer("Why was Jane denied?", null);

        assertThat(answer.reply()).contains("SG-Finance-Read");
        assertThat(answer.citations()).containsExactly("LDAP | Type: directory_identity");
        verify(requestSpec).user(anyString());
    }

    @Test
    void filtersByAValidDepartmentAndTreatsANullReplyAsEmpty() {
        when(responseSpec.content()).thenReturn(null);

        GroundedChatService.Answer answer = service.answer("Why?", "Marketing");

        assertThat(answer.reply()).isEmpty();
        verify(vectorStore).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void rejectsAnUnsafeDepartmentFilter() {
        assertThatThrownBy(() -> service.answer("Why?", "Marketing' OR 1=1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(GroundedChatService.DEPARTMENT_INVALID);
    }
}
