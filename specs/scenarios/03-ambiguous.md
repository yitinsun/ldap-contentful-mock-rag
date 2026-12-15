# Scenario 03 — decisions already made

The design notes disagree in a few places. v1 uses the picks below. Do not implement the discarded option.

| Topic | Discarded | v1 pick |
| --- | --- | --- |
| Directory and CMS | Live LDAP and Contentful SDK | MySQL 8 databases `ldap_directory` and `contentful_cms` on port 3307 |
| Vector table | Hand-built `enterprise_knowledge_vectors` (`BIGSERIAL` id) | Spring AI `vector_store` (UUID id) in `enterprise_db` |
| Retrieval | ONNX cross-encoder after vector search | pgvector similarity plus an optional `department` metadata filter, then a grounded prompt |
| Chat model | `gpt-4o-mini` at temperature 0.3 | `gpt-4o` at temperature 0, matching the simulation guide |
| When to embed | Embed on every save | Store first. Embed only on `POST /api/rag/index` |
| Advisor | `QuestionAnswerAdvisor` owns the prompt | `GroundedChatService` writes `[SOURCE \| Type: data_type]` itself |

Where `.assets/RAG-pipelines-simulation.md` still shows the hand-built vector table or the ONNX reranker, this file wins.
