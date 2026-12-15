# Agent governance (ldap-contentful-mock-rag)

Specs are binding. Do not invent routes, error strings, model ids, or coverage numbers.

File map: `.assets/SDD-Structure.txt`. Design notes `.assets/RAG-pipelines-implementation.md` and `.assets/RAG-pipelines-simulation.md` are inputs. Where they disagree with a spec, `specs/scenarios/03-ambiguous.md` is the v1 pick.

## Before any work

1. Read `.assets/SDD-Structure.txt`, `specs/greenfield/INSTRUCTIONS.md`, and `specs/greenfield/ORCHESTRATION_MANIFEST.md`.
2. Use the other specs only for their role:
   - Product: `specs/greenfield/PRD.md` and `specs/frontend/PRD.md`
   - Design: `specs/greenfield/SYSTEM_DESIGN.md` and `specs/frontend/DESIGN.md`
   - Stack: `specs/greenfield/TECH_STACK.md` and `specs/frontend/TECH_STACK.md`
   - Tests: both `TESTING_PLAN.md` files
   - Language: `specs/domain/glossary.md`
   - Wire contract: `specs/contracts/http.md`
   - Closed choices: `specs/scenarios/03-ambiguous.md`
3. `specs/brownfield/recap.md` writes documentation only. It does not change Java or the HTTP contract.

## Contract lock

Do not change paths or error strings in `specs/contracts/http.md`, and do not add a `backend/pom.xml` dependency absent from `TECH_STACK.md`, unless `GATE2_APPROVAL.txt` contains a line `[APPROVED: …]` written by a person. Do not invent that signature.

Repairing an implementation so it matches the current contract does not need a new signature.

## Tests and secrets

From `backend/`, `mvn clean test`. JaCoCo line ratio at least 0.80, with the exclusions in `TESTING_PLAN.md`. Tests use doubles. They must not call OpenAI, PostgreSQL, or MySQL. Max three repair retries, then stop.

Never write an API key or a database password value into `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`, or scenario Outputs. Name `OPENAI_API_KEY`, `PG_PASSWORD`, and `MYSQL_PASSWORD`; do not copy their values.

## Out of v1

WebSocket, SSE, chat memory, `@Tool` methods, Spring Security, actuator, springdoc, Redis, live LDAP, the Contentful SDK, and an ONNX cross-encoder.
