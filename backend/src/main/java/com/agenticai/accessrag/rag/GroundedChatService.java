package com.agenticai.accessrag.rag;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class GroundedChatService {

    static final String MESSAGE_REQUIRED = "Message is required";
    static final String DEPARTMENT_INVALID = "department is invalid";
    private static final Pattern DEPARTMENT = Pattern.compile("[\\p{L}0-9 ._-]{1,64}");

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public GroundedChatService(ChatClient chatClient, VectorStore vectorStore) {
        this.chatClient = chatClient;
        this.vectorStore = vectorStore;
    }

    public Answer answer(String message, String department) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException(MESSAGE_REQUIRED);
        }
        String filter = blankToNull(department);
        if (filter != null && !DEPARTMENT.matcher(filter).matches()) {
            throw new IllegalArgumentException(DEPARTMENT_INVALID);
        }

        SearchRequest.Builder search = SearchRequest.builder()
                .query(message.trim())
                .topK(8)
                .similarityThreshold(0.35);
        if (filter != null) {
            FilterExpressionBuilder filters = new FilterExpressionBuilder();
            search.filterExpression(filters.or(
                    filters.eq("department", filter),
                    filters.eq("department", "Global")).build());
        }
        List<Document> hits = vectorStore.similaritySearch(search.build());
        if (hits == null) {
            hits = List.of();
        }

        String context = hits.stream()
                .map(doc -> "[%s | Type: %s]%n%s".formatted(sourceTag(doc), dataType(doc), doc.getText()))
                .reduce((left, right) -> left + "\n\n---\n\n" + right)
                .orElse("(no retrieved documents)");
        String userPrompt = """
                Context:
                %s

                Question: %s

                Answer:
                """.formatted(context, message.trim());
        String reply = chatClient.prompt().user(userPrompt).call().content();
        List<String> citations = hits.stream().map(doc -> sourceTag(doc) + " | Type: " + dataType(doc)).distinct().toList();
        return new Answer(reply == null ? "" : reply, citations);
    }

    private static String sourceTag(Document doc) {
        Object source = doc.getMetadata().get("source");
        return source == null ? "UNKNOWN" : source.toString().toUpperCase(Locale.ROOT);
    }

    private static String dataType(Document doc) {
        Object type = doc.getMetadata().get("data_type");
        return type == null ? "unknown" : type.toString();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public record Answer(String reply, List<String> citations) {}
}
