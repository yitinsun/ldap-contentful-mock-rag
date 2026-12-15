# System design

The file map is `.assets/SDD-Structure.txt`. HTTP is `specs/contracts/http.md`.

## Flow

`RecordController` writes and lists source rows through `RecordStoreService`. PostgreSQL uses the primary `JdbcTemplate` and `transactionManager`. MySQL uses `mysqlJdbcTemplate` and `mysqlTx` from `DataSourcesConfig`.

`RagController` `POST /api/rag/index` calls `RagPipelineService.indexStoredRecords()`. That method rebuilds three vector sources:

- `postgresql` from `listUsers()`, text shaped as the simulation guide's user profile
- `ldap` from `listPersons()`, text shaped as the simulation guide's LDAP identity
- `contentful` from `listPublishedAccessPolicies()`, text shaped as the simulation guide's policy document

Each rebuild deletes the previous pgvector rows for that `source`, splits with `TokenTextSplitter` (chunk 500, minimum 1 character), and adds the chunks. Metadata keys are `source`, `data_type`, and `department`. A user row copies `department` from the directory person with the same email.

`POST /api/chat` calls `GroundedChatService`. It searches Spring AI's pgvector store (`topK` 8, similarity threshold 0.35). When `department` is set, the filter keeps that department and every `Global` policy. The user prompt inlines `[SOURCE | Type: data_type]` blocks. `RagConfig` sets the system prompt from the simulation guide. The client has no retrieval advisor, so the citation format stays in this service.

`ApiExceptionHandler` maps `IllegalArgumentException` to 400, `DataAccessException` to 503 database, and `ModelCallException` to 503 model.

`CorsConfig` allows `http://localhost:5173` on `/api/**` for `GET`, `POST`, and `OPTIONS`.

## Table boundary

Source tables are the simulation schemas: `users`, `app_permissions`, `ldap_directory.*`, `contentful_cms.entries`. The vector index is Spring AI's `vector_store` in `enterprise_db`, not `enterprise_knowledge_vectors`. See `specs/scenarios/03-ambiguous.md`.
