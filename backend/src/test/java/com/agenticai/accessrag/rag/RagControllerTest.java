package com.agenticai.accessrag.rag;

import com.agenticai.accessrag.web.ModelCallException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RagControllerTest {

    @Test
    void chatWrapsAModelFailure() {
        RagPipelineService pipeline = mock(RagPipelineService.class);
        GroundedChatService chat = mock(GroundedChatService.class);
        when(chat.answer("hello", null)).thenThrow(new IllegalStateException("missing key"));
        RagController controller = new RagController(pipeline, chat);

        assertThatThrownBy(() -> controller.chat(new RagController.ChatRequest("hello", null)))
                .isInstanceOf(ModelCallException.class);
    }

    @Test
    void chatReturnsCitations() {
        RagPipelineService pipeline = mock(RagPipelineService.class);
        GroundedChatService chat = mock(GroundedChatService.class);
        when(chat.answer("Why?", null)).thenReturn(new GroundedChatService.Answer("Denied.", List.of("LDAP | Type: directory_identity")));
        RagController controller = new RagController(pipeline, chat);

        RagController.ChatResponse response = controller.chat(new RagController.ChatRequest("Why?", null));

        assertThat(response.reply()).isEqualTo("Denied.");
        assertThat(response.citations()).containsExactly("LDAP | Type: directory_identity");
        assertThat(response.timestamp()).isNotBlank();
    }

    @Test
    void chatRethrowsValidationAndDatabaseFailures() {
        RagPipelineService pipeline = mock(RagPipelineService.class);
        GroundedChatService chat = mock(GroundedChatService.class);
        when(chat.answer("bad", null)).thenThrow(new IllegalArgumentException("Message is required"));
        RagController controller = new RagController(pipeline, chat);

        assertThatThrownBy(() -> controller.chat(new RagController.ChatRequest("bad", null)))
                .isInstanceOf(IllegalArgumentException.class);

        when(chat.answer("db", null)).thenThrow(new DataAccessResourceFailureException("down"));
        assertThatThrownBy(() -> controller.chat(new RagController.ChatRequest("db", null)))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void indexRethrowsADatabaseFailureAndWrapsAModelFailure() {
        RagPipelineService pipeline = mock(RagPipelineService.class);
        RagController controller = new RagController(pipeline, mock(GroundedChatService.class));
        doThrow(new DataAccessResourceFailureException("down")).when(pipeline).indexStoredRecords();
        assertThatThrownBy(controller::index).isInstanceOf(DataAccessResourceFailureException.class);

        doThrow(new IllegalStateException("no key")).when(pipeline).indexStoredRecords();
        assertThatThrownBy(controller::index).isInstanceOf(ModelCallException.class);
    }

    @Test
    void indexReturnsTheReport() {
        RagPipelineService pipeline = mock(RagPipelineService.class);
        when(pipeline.indexStoredRecords()).thenReturn(new RagPipelineService.IndexReport(3, 1, 1, 1));
        RagController controller = new RagController(pipeline, mock(GroundedChatService.class));

        assertThat(controller.index().chunks()).isEqualTo(3);
    }
}
