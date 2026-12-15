package com.agenticai.accessrag.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagConfig {

    public static final String SYSTEM_PROMPT = """
            You are an Enterprise User Access and Identity Assistant.
            Answer using ONLY the context retrieved from PostgreSQL, LDAP, and Contentful.
            GUIDELINES:
            1. If the information is missing or contradictory, state clearly what data is missing.
            2. Cross-reference identity data (LDAP) with app status (PostgreSQL) and company SOPs (Contentful).
            3. Do not assume or invent permissions that are not explicitly stated in the context.
            4. Cite the context tag for each claim, for example [POSTGRESQL | Type: user_status].
            """;

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder.defaultSystem(SYSTEM_PROMPT).build();
    }
}
