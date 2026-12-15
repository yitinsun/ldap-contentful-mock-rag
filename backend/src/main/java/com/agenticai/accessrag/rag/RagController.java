package com.agenticai.accessrag.rag;

import com.agenticai.accessrag.web.ModelCallException;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api")
public class RagController {

    private final RagPipelineService pipeline;
    private final GroundedChatService chat;

    public RagController(RagPipelineService pipeline, GroundedChatService chat) {
        this.pipeline = pipeline;
        this.chat = chat;
    }

    public record ChatRequest(String message, String department) {}

    public record ChatResponse(String reply, String timestamp, List<String> citations) {}

    @PostMapping("/rag/index")
    public RagPipelineService.IndexReport index() {
        try {
            return pipeline.indexStoredRecords();
        } catch (DataAccessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new ModelCallException(ex);
        }
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request) {
        try {
            GroundedChatService.Answer answer = chat.answer(request.message(), request.department());
            return new ChatResponse(answer.reply(), Instant.now().toString(), answer.citations());
        } catch (IllegalArgumentException | DataAccessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new ModelCallException(ex);
        }
    }
}
