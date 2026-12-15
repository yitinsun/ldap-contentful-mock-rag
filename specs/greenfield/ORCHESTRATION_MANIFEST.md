# Orchestration manifest

The file map is `.assets/SDD-Structure.txt`.

## Order

1. Specs and governance agree with each other.
2. Source records can be stored in PostgreSQL and both MySQL databases.
3. `POST /api/rag/index` rebuilds pgvector from those records.
4. `POST /api/chat` answers from that index.
5. `mvn clean test` in `backend/` is green before calling the feature done.

## High impact — stop

- Editing paths or error strings in `specs/contracts/http.md` without `GATE2_APPROVAL.txt`
- Adding a `backend/pom.xml` dependency that is not in `TECH_STACK.md`
- Pointing the vector store at Redis, or at `enterprise_knowledge_vectors`
- Embedding inside a record-save call
- Lowering the 0.80 line bar

## v1 already chosen

See `specs/scenarios/03-ambiguous.md`. Do not reopen those picks while fixing a bug that the chosen design already covers.
