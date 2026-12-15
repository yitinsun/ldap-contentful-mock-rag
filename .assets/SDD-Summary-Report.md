# SDD summary — ldap-contentful-mock-rag

Written 2026-12-15 from the specs and the build that followed them. The procedure is `specs/brownfield/recap.md`.

This report does not generate code.

## Contents

1. [What Spec-Driven Development meant on this project](#1-what-spec-driven-development-meant-on-this-project)
2. [Every markdown file — key points](#2-every-markdown-file--key-points)
3. [Important considerations](#3-important-considerations)
4. [Naming conventions](#4-naming-conventions-here-and-how-other-projects-name-the-same-ideas)
5. [Common issues and what to do](#5-common-issues-and-what-to-do)
6. [Short reading order](#6-short-reading-order)

## 1. What Spec-Driven Development meant on this project

Spec-Driven Development (SDD) here means `.assets/SDD-Structure.txt` plus the markdown under `specs/` are the source of behavior. Code is a later reading of those files. An agent does not invent a path, an error string, a model id, a Maven dependency, or a coverage number that the specs do not already name.

The experience of this repo split SDD into four kinds of document:

| Kind | Where | Role |
| --- | --- | --- |
| Generator specs | `specs/greenfield/` and `specs/frontend/` | These files are allowed to cause code, at their gates. |
| Documentation playbooks | `specs/brownfield/recap.md` and `specs/brownfield/refactor-ui.md` | They write brochures or constrain the page. They do not change Java or the HTTP contract. |
| Evaluation indexes | `specs/scenarios/` | They record what should be true. They do not create tasks or code. |
| Agent controls | `AGENTS.md`, `INSTRUCTIONS.md`, `ORCHESTRATION_MANIFEST.md`, `.cursor/rules/*.mdc`, `.cursor/skills/access-rag-sdlc/SKILL.md` | These tell the agent when to stop. They are not the product. |

The design notes `.assets/RAG-pipelines-implementation.md` and `.assets/RAG-pipelines-simulation.md` supplied the domain. Where they disagree, `specs/scenarios/03-ambiguous.md` is the v1 pick.

### What worked

- Gate 2 is a file. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. Repairing the implementation so it matches the current contract does not need a new signature. A new path, a new error string, or a dependency absent from `TECH_STACK.md` still waits for a human line. Do not invent that signature.
- Product, design, stack, tests, the wire contract, and the closed choices were separate files. Paths and JSON fields exist in both `specs/greenfield/PRD.md` and `specs/contracts/http.md`, and they match.
- The build stayed the ordered pipeline: store records in PostgreSQL and both MySQL databases, then `POST /api/rag/index`, then `POST /api/chat`. A save does not embed. Tests use doubles. They do not call OpenAI, PostgreSQL, or MySQL.
- `mvn clean test` in `backend/` finished at 2026-12-15T03:44:11Z: 25 tests, 0 failures, 0 errors, JaCoCo line ratio 0.867549668874172 (262 covered, 40 missed) from `backend/target/site/jacoco/jacoco.csv`. Scenario 01 dates that same run 2026-12-14. The client plan has no coverage percentage, so none was invented.
- No application image exists. `stage1_epoch_ms` and `stage7_epoch_ms` stay null, so end-to-end latency stays null.
- The React page speaks the record, index, and chat JSON and does not add routes. `specs/brownfield/refactor-ui.md` keeps one panel on screen. The page opens on the dialogue panel. The store panel uses the same forest, parchment, and teal palette, in a centered `max-w-3xl` column.

### Tendency

SDD in this form tends toward small, named artifacts and hard stops.

- One behavior, one file role. A design note that mentions live LDAP, the Contentful SDK, a hand-built vector table, an ONNX cross-encoder, or embed-on-save stays context until `03-ambiguous.md` picks the other option.
- High-impact moves (a new path or error string, a `pom` dependency outside `TECH_STACK.md`, pointing the vector store at Redis or at `enterprise_knowledge_vectors`, embedding inside a save, lowering the 80% bar) wait for a human signature.
- Ambiguity is a written pick: MySQL 8 on port 3307, Spring AI `vector_store`, pgvector similarity plus a department filter, `gpt-4o` at temperature 0, embed only on index, and `GroundedChatService` owns the citation line.
- The agent is governed by files it must re-read (`AGENTS.md`, rules), not by chat memory.
- The risk that grows with SDD is drift. The simulation note still names `enterprise_knowledge_vectors` and an ONNX reranker. The glossary's department sentence is narrower than `SYSTEM_DESIGN.md`. Specs win, and `03-ambiguous.md` wins when a design note disagrees.

### Technology the specs actually bound

**Backend.** Java 21, Spring Boot parent 4.1.1, Spring AI BOM 2.0.1, Maven from `backend/`, artifact `access-rag-backend`, package `com.agenticai.accessrag`. Servlet MVC, not WebFlux. JaCoCo 0.8.12 line coverage at least 0.80, excluding `AccessRagApplication` and `com.agenticai.accessrag.config.*`. The recorded ratio is the full CSV sum. Allow-list: `spring-boot-starter-webmvc`, `spring-boot-starter-jdbc`, `spring-ai-starter-model-openai`, `spring-ai-starter-vector-store-pgvector`, `org.postgresql:postgresql`, `com.mysql:mysql-connector-j`, and `spring-boot-starter-test`. No Spring Security, springdoc, actuator, WebFlux, Redis, the Contentful Java SDK, UnboundID, LangChain4j ONNX, or JPA.

**Models.** Chat `gpt-4o` at temperature 0. Embeddings `text-embedding-3-small`, 1536 dimensions. `OPENAI_API_KEY` has no committed value. The process loads `../.env` when the working directory is `backend/`.

**Data.** PostgreSQL `enterprise_db` on `localhost:5432` holds `users`, `app_permissions`, and Spring AI's `vector_store` (UUID, HNSW, cosine, `initialize-schema: true`). MySQL 8 container `rag-mysql-sim` on port 3307 holds `ldap_directory` and `contentful_cms`. Port 3307 is required because the Windows `MySQL80` service owns 3306. Properties `PG_USER`, `PG_PASSWORD`, `MYSQL_USER`, and `MYSQL_PASSWORD` have documented simulation defaults in `TECH_STACK.md`. This brochure does not copy those values. Retrieval is the top 8 chunks at similarity 0.35. A set department keeps that department and every `Global` policy. A user chunk copies `department` from the directory person with the same email.

**Contract.** `specs/contracts/http.md` matches the PRD. Store is `GET` and `POST` under `/api/records/users`, `/api/records/persons`, and `/api/records/entries`. Index is `POST /api/rag/index`. Chat is `POST /api/chat`. A blank message is 400 `{"error":"Message is required"}`. A bad department is 400 `{"error":"department is invalid"}`. A database failure is 503 `{"error":"A database is unreachable"}`. A model failure is 503 `{"error":"The language model is unavailable"}`.

**Frontend.** Node is not a backend dependency. React 19, Vite 8, TypeScript 7, Tailwind CSS 4, and `lucide-react`. Port 5173. HTTP only through `frontend/src/api.ts`. CORS on the backend allows `http://localhost:5173`. No router, no component kit, and no coverage percentage.

**Evidence files (not markdown).** `GATE2_APPROVAL.txt`, `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`, `backend/target/site/jacoco/jacoco.csv`.

## 2. Every markdown file — key points

### Root

#### `README.md`

How to run the lab: start `postgres-pgvector` and `rag-mysql-sim`, copy `.env.example` to `.env`, set `OPENAI_API_KEY` there, then `mvn spring-boot:run` from `backend/` and `npm run dev` from `frontend/`. Open `http://localhost:5173`. Save records, index, then ask. `.env` is not committed.

**Consideration.** The backend reads `.env` only when the working directory is `backend/`, through `spring.config.import: optional:file:../.env[.properties]`. An empty `OPENAI_API_KEY` in the process environment overrides the file. Do not start a second backend while port 8080 is taken.

#### `AGENTS.md`

The halt document the agent reads first. Lists which spec has which role. Contract lock. Tests from `backend/` with doubles, three retries, then stop. Secrets are named and not copied. Out of v1: WebSocket, SSE, chat memory, `@Tool` methods, Spring Security, actuator, springdoc, Redis, live LDAP, the Contentful SDK, and an ONNX cross-encoder. The React client does not add routes. `specs/brownfield/recap.md` writes documentation only.

**Consideration.** A new path, a live directory, or a second vendor is still a stop. This recap does not authorize them.

### `.assets/`

#### `RAG-pipelines-implementation.md`

The long design note for a Java 21 pipeline across PostgreSQL, live LDAP, and Contentful, with an ONNX cross-encoder. Samples use UnboundID and the Contentful Java SDK.

**Consideration.** This note is an input. `03-ambiguous.md` discards live LDAP, the Contentful SDK, and the ONNX reranker. Do not copy a password from the note into specs, the audit log, metrics, scenario Outputs, or this brochure.

#### `RAG-pipelines-simulation.md`

The same pipeline with MySQL 8 standing in for LDAP and Contentful. Metadata tags stay `ldap` and `contentful`. It still draws `enterprise_knowledge_vectors` and a cross-encoder stage, and its library table still lists the ONNX scorer and the OpenAI Java SDK.

**Consideration.** `03-ambiguous.md` wins. v1 uses Spring AI `vector_store`, `spring-ai-starter-model-openai`, and no ONNX artifact. The mock database passwords in this note stay out of lineage files.

#### `SDD-Structure.txt`

The file map. Specs win when a design note disagrees.

**Consideration.** A new generator file belongs in this map and in `AGENTS.md` together. A brochure does not generate code, but it still belongs on the map so the next agent can find it.

#### `Chatbot-Guidelines.md`

Brochure for the person on the page: why the lab exists, the ten design principles, the turn diagram, and the page manual. It does not add paths. Start steps are repeated in short form. The key and the database passwords are named and not copied.

**Consideration.** If a path, a model id, or a status string changes, edit the contract or the frontend PRD first, then this brochure. Do not let the brochure become a second contract.

#### `SDD-Summary-Report.md`

This file. It judges the tree. It does not generate code.

**Consideration.** Update it when a signed playbook changes the stack. Do not paste a new coverage ratio here until `mvn clean test` has produced it.

### `specs/greenfield/`

These files generate the first backend.

#### `PRD.md`

An administrator stores who someone is, which groups they belong to, and which policy applies, then asks why access was granted or denied. Port 8080 is in the contract. Store calls do not embed. Index includes published `accessPolicy` entries and leaves drafts and other content types out. The reply uses retrieved context and cites `SOURCE | Type: data_type`.

**Consideration.** Live LDAP, the Contentful Delivery API, an ONNX cross-encoder, chat memory, WebSocket, SSE, Spring Security, and a second model provider stay out of v1 until a new signed playbook names them. This recap does not.

#### `SYSTEM_DESIGN.md`

`RecordController` and `RecordStoreService` write PostgreSQL through the primary `JdbcTemplate` and MySQL through `mysqlJdbcTemplate` and `mysqlTx`. `RagPipelineService` rebuilds sources `postgresql`, `ldap`, and `contentful`. Each rebuild deletes that source, splits with `TokenTextSplitter` (chunk 500, minimum 1 character), and adds the chunks. Metadata keys are `source`, `data_type`, and `department`. A user row copies `department` from the directory person with the same email. `GroundedChatService` searches top 8 at similarity 0.35. A department filter keeps that department and every `Global` policy. `RagConfig` sets the system prompt. There is no retrieval advisor. `ApiExceptionHandler` maps validation to 400 and database or model failure to 503.

**Consideration.** Do not put `QuestionAnswerAdvisor`, chat memory, or a `@Tool` beside this service. The citation line stays in `GroundedChatService`.

#### `TECH_STACK.md`

The backend allow-list and the running YAML. Chat `gpt-4o` at temperature 0. Embedding `text-embedding-3-small`. pgvector HNSW, cosine, 1536 dimensions, schema initialized on startup. MySQL URL is quoted, port 3307, `sslMode=DISABLED`. JaCoCo 0.8.12, line ratio at least 0.80, with the two exclusions. `OPENAI_API_KEY` has no committed value.

**Consideration.** A dependency that is not on this list is high impact. Do not add Redis, UnboundID, the Contentful SDK, or an ONNX scorer. Do not copy `PG_PASSWORD` or `MYSQL_PASSWORD` into this summary. The documented simulation defaults stay in `TECH_STACK.md`.

#### `TESTING_PLAN.md`

`mvn clean test` from `backend/`. Zero failures, no `@Disabled` or `@Ignore`. The named tests cover validation, the three document texts, chunk counts, a blank message, a citation tag, a rejected department, the chat reply, the model-failure wrapper, the index report, and both 503 strings. Three failed repairs, then stop. The suite must not call OpenAI, PostgreSQL, or MySQL.

**Consideration.** Do not delete a row from this file to make a live database call easier. The measured run is the 25-test result in scenario 01 and in `SDLC_METRICS.json`.

#### `INSTRUCTIONS.md`

Read the file map, this file's sibling instructions, and the manifest. Keep the PRD and `http.md` on the same paths and error strings. Do not invent a Gate 2 signature. Append `SDLC_AUDIT_LOG.json` when behavior changes. Update metrics only from a real JaCoCo CSV. Never store `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD` values.

**Consideration.** Do not rewrite `SDLC_AUDIT_LOG.json` with a tool that reorders history. Append.

#### `ORCHESTRATION_MANIFEST.md`

Order: specs agree, source records can be stored, index rebuilds pgvector, chat answers from that index, then `mvn clean test` is green. High impact stops match `AGENTS.md`, and they also stop a vector store pointed at Redis or at `enterprise_knowledge_vectors`, and embedding inside a save.

**Consideration.** `stage1_epoch_ms` and `stage7_epoch_ms` are still null. Do not mark a container stage done. No application image was built.

### `specs/domain/`

#### `glossary.md`

Operational state, LDAP simulation, Contentful simulation, store, index, citation, and department filter. Source tags are `postgresql`, `ldap`, and `contentful`. Data types are `user_status`, `directory_identity`, and `access_policy`. Store does not embed. Index rebuilds the Spring AI table.

**Consideration.** The glossary says a department filter keeps documents whose `department` equals the request. `SYSTEM_DESIGN.md` and `GroundedChatService` also keep every `Global` policy. Follow the design until the glossary sentence is brought in line. Do not invent a conversation id. There is none in v1.

### `specs/contracts/`

#### `http.md`

The wire contract. Same paths and fields as the PRD. Store validation messages are the strings in that file, including `userId must be a positive number`, `email is required`, `appName and accessLevel must both be set`, `samAccountName is required`, `department is required`, `groups must be simple names`, and the entry field messages. Index returns `chunks`, `postgresql`, `ldap`, and `contentful`. Only published `accessPolicy` entries are indexed. Chat citations are distinct `SOURCE | Type: data_type` tags. There is no conversation id and no token stream. Response bodies must not contain `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD`.

**Consideration.** Adding a path or an error string is a re-plan, not a client convenience. Matching the current contract is allowed without a new signature.

### `specs/brownfield/`

#### `recap.md`

This documentation playbook. It writes brochures under `.assets/` and lists them in `SDD-Structure.txt`. It does not change Java, the React page, or `http.md`. A second playbook needs a new human signature in `GATE2_APPROVAL.txt`.

**Consideration.** `refactor-ui.md` is already a second file on the map, and the page follows it. The approval line in `GATE2_APPROVAL.txt` does not name that playbook. Do not invent a new `[APPROVED: …]` line. A later product change is a new numbered playbook and a new human signature.

#### `refactor-ui.md`

One panel at a time. The page opens on the dialogue panel, tells the user to prepare source records first, and switches to the store immediately. The store panel uses the forest photograph, parchment, and teal. Both panels use a centered `max-w-3xl` column. Saving, indexing, asking, and the startup list loads stay as they were.

**Consideration.** Panel state is not a new route. Do not put the index call on a save button.

### `specs/scenarios/`

Evaluation indexes. They do not generate code.

#### `01-greenfield.md`

The from-scratch path. Outputs record `mvn clean test` in `backend/` on 2026-12-14: 262 covered, 40 missed, ratio 0.867549668874172, from `backend/target/site/jacoco/jacoco.csv`. The container image was not built.

**Consideration.** Do not paste a later smoke over that ratio. They are different measurements. Do not mark a stage-7 image done while `stage7_epoch_ms` is null.

#### `02-brownfield.md`

Names `recap.md` as documentation only. Outputs name this brochure and `.assets/Chatbot-Guidelines.md`. No new test run belongs in this file until a command was actually run.

**Consideration.** The store, index, and chat implementation, and the one-panel page, were greenfield or frontend-spec work. Do not reclassify them as extra playbooks.

#### `03-ambiguous.md`

Written picks: MySQL 8 databases `ldap_directory` and `contentful_cms` on port 3307, Spring AI `vector_store`, pgvector similarity plus a department filter, `gpt-4o` at temperature 0, embed only on `POST /api/rag/index`, and `GroundedChatService` writes the citation. Discarded: live LDAP and the Contentful SDK, `enterprise_knowledge_vectors`, an ONNX cross-encoder, `gpt-4o-mini` at 0.3, embed-on-save, and `QuestionAnswerAdvisor`.

**Consideration.** An option table without a v1 pick will be implemented as whichever option the agent prefers. This file has a pick.

### `specs/frontend/`

#### `specs/frontend/PRD.md`

One page, one panel. It opens on the dialogue panel, which tells the user to prepare source records and switches to the store. The store has the three forms. Save calls `POST /api/records/*` and refreshes the lists. The index button, only on the store panel, calls `POST /api/rag/index`. Ask calls `POST /api/chat`. The page loads the three lists on startup. Switching panels does not add a route and does not drop the other panel's state.

**Consideration.** The client must not add a route. A local error string is not a new JSON field.

#### `DESIGN.md`

Both panels use Unsplash `photo-1441974231531-c6227db76b6e`, covered by `#10241c` at about 75% opacity, with content in a centered `max-w-3xl` column. User bubbles and primary buttons are `#1f6f5b` with parchment text `#f4efe4`. Assistant bubbles, cards, and the composer are parchment with ink `#2c2416`.

**Consideration.** A second page, a thread sidebar, or the Redis assistant's indigo bubbles and cyan drawer breaks this file even if the posts still work.

#### `specs/frontend/TECH_STACK.md`

React 19, Vite 8, Tailwind CSS 4 via `@tailwindcss/vite`, TypeScript 7, and `lucide-react`. Dev server port 5173. No router, no component library, no chat SDK. `frontend/src/api.ts` is the only HTTP client.

**Consideration.** Do not add a router, a markdown package, or an auth library. Exact pins live in `frontend/package.json`.

#### `specs/frontend/TESTING_PLAN.md`

`npm run build` must pass. Manual checks: save does not index, index shows the three chunk counts, ask shows a teal user bubble and a parchment assistant bubble with citations, and a stopped backend shows the error on the panel that made the call. Switching panels does not clear the other panel. No coverage percentage.

**Consideration.** Do not invent a frontend coverage gate to mirror JaCoCo.

### `.cursor/rules/`

Markdown with YAML frontmatter. The extension is `.mdc`.

#### `00-lifecycle.mdc`

`alwaysApply`. Short form of `AGENTS.md`: contract lock, store then index then chat, three retries, no invented coverage, no secrets in lineage. The client does not add routes.

**Consideration.** This file is in force on every chat. A brochure cannot quietly add a path.

#### `10-backend-java.mdc`

Applies to `backend/**`. Restates Boot 4.1.1, Spring AI 2.0.1, package `com.agenticai.accessrag`, the two datasources, no embed on save, delete-then-add per source, and the exact error strings.

**Consideration.** A frontend edit does not load this contract. `AGENTS.md` still blocks a new route at the repo root.

#### `20-frontend-react.mdc`

Applies to frontend TypeScript. One panel, dialogue first, forest photograph, parchment cards, teal `#1f6f5b`. HTTP only through `api.ts`. Save does not index.

**Consideration.** The rule is a pointer. Versions and layout live in the frontend specs and `refactor-ui.md`.

### Skill

#### `.cursor/skills/access-rag-sdlc/SKILL.md`

Opt-in checklist (`disable-model-invocation`). When attached, the agent re-reads `AGENTS.md`, the file map, the greenfield instructions, and the manifest, then obeys Gate 2. Store, then index, then chat. The recap does not generate Java or React.

**Consideration.** The skill is not a second product spec. If it and `PRD.md` diverge, `PRD.md` wins and the skill should be corrected.

## 3. Important considerations

1. Separate files that generate code from files that only judge it.
2. Put the human gate in a file the agent can read, with the line `[APPROVED: …]`, before a contract change or an unlisted dependency. The current line is `[APPROVED: yitin]`. Do not invent another.
3. One public contract. The page does not invent a path, and a brochure does not add one.
4. Name dependencies. An unlisted library is a stop.
5. Record ambiguous phrases as a pick. Do not emit live LDAP, the Contentful SDK, or an ONNX reranker "for later."
6. Copy measurements. Do not estimate coverage or claim an image was built. The measured ratio is 0.867549668874172 (262 covered, 40 missed). The JaCoCo check excludes the application class and `config.*`. The number in metrics is the full CSV sum.
7. Keep secrets in the property placeholder. Lineage names `OPENAI_API_KEY`, `PG_PASSWORD`, and `MYSQL_PASSWORD`. It does not copy their values. Simulation defaults stay in `TECH_STACK.md`.
8. Keep agent instructions shorter than the product spec, and point at it.
9. When `PRD.md` or `SYSTEM_DESIGN.md` changes mid-run, go back to the first stage in the manifest.
10. Store, then index, then chat. A save must not call `VectorStore`.
11. Qualify MySQL tables as `ldap_directory.*` and `contentful_cms.*`. Quote the `groups` alias, because `groups` is reserved in MySQL 8.
12. Open the page at `http://localhost:5173`. CORS allows that origin. `http://127.0.0.1:5173` is a different origin.
13. Run Maven from `backend/`. There is no root aggregator `pom.xml`. Give the test JVM `MAVEN_OPTS=-Xmx512m` on this machine, and do not run `mvn test` and `npm` at the same time.

## 4. Naming conventions here, and how other projects name the same ideas

This repo uses role names in `ALL_CAPS` for the first build. Brownfield files are a single kebab-case name because they are not a sequence of product changes.

| File | What it holds |
| --- | --- |
| `PRD.md` | What the administrator and the store, index, and chat posts do |
| `SYSTEM_DESIGN.md` | Record store, index rebuild, and grounded chat |
| `TECH_STACK.md` | Versions and the dependency allow-list |
| `TESTING_PLAN.md` | Cases and the command |
| `INSTRUCTIONS.md` | How the agent logs and what it must not do |
| `ORCHESTRATION_MANIFEST.md` | Order and high-impact stops |
| `DESIGN.md` | Visual spec for the one page |
| `glossary.md` | Shared language |
| `http.md` | Paths, JSON fields, and error strings |
| `recap.md` | How to write a brochure |
| `refactor-ui.md` | One panel, dialogue first, shared column width |
| `01-greenfield.md` | The scenario, not a task list |
| `03-ambiguous.md` | Options, the v1 pick, and the halt |
| `00-lifecycle.mdc` | The agent rule that loads on every chat |
| `AGENTS.md` | Entry point at the repo root |
| `SKILL.md` | Entry point inside one skill folder |
| `SDD-Structure.txt` | The control tree. It wins until a human edits it |

Variations used by other documentation practices. These are naming habits, not a requirement to rename this repo.

### GitHub Spec Kit

`specs/<feature>/spec.md`, `plan.md`, `tasks.md`, sometimes `constitution.md`. This repo splits that trio into `PRD`, `SYSTEM_DESIGN`, `TECH_STACK`, and the manifest. It does not keep a `tasks.md`. A playbook is the closest thing to a task, and it still needs a signature before a contract change.

### AWS Kiro-style specs

`.kiro/specs/<feature>/requirements.md`, `design.md`, `tasks.md`. `requirements.md` corresponds to `PRD.md`. `design.md` folds together what this repo keeps apart as `SYSTEM_DESIGN.md` and `TECH_STACK.md`.

### BMAD and similar agile agent kits

`prd.md`, `architecture.md`, and one file per user story. Names are lowercase. This repo uses documentation playbooks instead of a story file. A product change would be the next numbered file, not a rename of `recap.md`.

### arc42

Numbered sections in one book, from goals through glossary. This repo numbers the greenfield scenario. Quality goals live in the PRD and the manifest. There is no latency number. Retrieval width is the control: top 8 at 0.35, plus the department filter.

### Architecture Decision Records

`docs/adr/0001-short-title.md`. Each file is one decision. This repo's `03-ambiguous.md` is the decision log. `GATE2_APPROVAL.txt` is a signature, not an ADR. `recap.md` is a writing procedure, not an ADR.

### Diátaxis

Tutorials, how-to, reference, explanation. `README.md` is the how-to for the key, the two databases, and the two processes. `Chatbot-Guidelines.md` is the how-to for the page. `TECH_STACK.md` and `http.md` are reference. `SYSTEM_DESIGN.md` is explanation plus reference. There is no tutorial folder.

### C4

Context, container, component, code. The container picture is `SYSTEM_DESIGN.md` plus the ports in `TECH_STACK.md`: the page on 5173, the service on 8080, PostgreSQL on 5432, and MySQL on 3307. No application image. A larger estate would split those levels into their own files.

### Contract-first HTTP

The path list is the spec and a long design note is optional. This repo is dual: `PRD.md` and `http.md` must match. Retrieval width, chunk size, and which content types are indexed do not fit a JSON schema cleanly, which is why `SYSTEM_DESIGN.md` exists.

### Agent entrypoints

`AGENTS.md` at the root and `SKILL.md` in `.cursor/skills/access-rag-sdlc/`. Cursor rules use `.mdc` and YAML frontmatter (`description`, `globs`, `alwaysApply`). `.md` is for humans and generators. `.mdc` is for the editor to load on a glob.

### What to keep stable in this repo

Do not rename `PRD.md` or `http.md` without a re-plan. The gates cite these paths. A new product playbook should be the next number and a kebab-case verb phrase, and it needs a human signature before a contract change. A new decision that is not a task belongs in `specs/scenarios/`, not in a new `tasks.md`.

## 5. Common issues and what to do

| Issue | What to do |
| --- | --- |
| The agent starts changing paths or error strings before anyone has approved the design. | Refuse until `GATE2_APPROVAL.txt` has a line `[APPROVED: …]`. The current line is `[APPROVED: yitin]`. Matching the current contract is allowed. Do not invent a new signature. |
| A new library is small and not on the allow-list. | Stop. Do not add the dependency first. |
| Someone asks for WebSocket, SSE, chat memory, a `@Tool`, Spring Security, actuator, springdoc, Redis, live LDAP, the Contentful SDK, or an ONNX cross-encoder. | Record the refusal. The v1 pick is HTTP, MySQL simulations, Spring AI `vector_store`, and `GroundedChatService`. |
| Scenario Outputs quote a coverage ratio that JaCoCo did not produce. | Copy the line counts from `backend/target/site/jacoco/jacoco.csv` after `mvn clean test`. The 2026-12-15T03:44:11Z sum is 262 covered and 40 missed. If the csv is missing, run the tests. Do not invent the ratio. |
| The audit log contains an API key or a database password. | Redact the value. Name `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD` only. Append a note that does not repeat the value. |
| Rewriting `SDLC_AUDIT_LOG.json` reorders keys. | Append with a precise edit before the closing bracket. |
| `mvn clean test` fails. | Fix the code. Do not add `@Disabled` or `@Ignore`. Stop after three failed repairs. Do not lower the 0.80 bar. |
| Maven fails while mapping a large heap, or the machine pages heavily. | From `backend/`, set `MAVEN_OPTS=-Xmx512m`. Do not run the Maven suite and `npm` together. |
| `mvn spring-boot:run` cannot find the project. | Run it from `backend/`. There is no root aggregator pom. |
| The key is in `.env` and chat still says the language model is unavailable. | Start Maven from `backend/` so `../.env` loads. Remove `OPENAI_API_KEY` from that process if it is set to empty. Do not print the value. |
| Persons return 503 and the cause mentions `groups`. | Qualify `ldap_directory` and `contentful_cms` in SQL. Alias the group list as `` `groups` ``. `groups` is reserved in MySQL 8. |
| The app is pointed at port 3306. | Use 3307. The Windows `MySQL80` service owns 3306. The simulation container is `rag-mysql-sim`. |
| A department filter drops user grants or Global policies. | User chunks need `department` copied from the directory person with the same email. The filter keeps that department and every `Global` policy. Reindex after the source rows change. |
| A save also embeds. | Saving calls only `POST /api/records/*`. Embedding happens on `POST /api/rag/index`. |
| Indexed text still shows an old email or an old policy title. | Correct the source row, restart so the new index code is loaded, then call `POST /api/rag/index` again. Spring Boot does not hot-reload those classes. |
| Port 8080 is already in use. | A previous `mvn spring-boot:run` is still listening. Stop that process before starting another. |
| The page on `http://127.0.0.1:5173` cannot call the API. | Open `http://localhost:5173`. CORS allows that origin only. |
| The assistant line says it cannot reach `http://localhost:8080`. | Start the backend, then send again. The error stays on the panel that made the call. |
| The container is described as running. | No application image was built. Port 8080 is the Maven process. PostgreSQL is `postgres-pgvector`. MySQL is `rag-mysql-sim`. |
| Two specs disagree on a path or a JSON field. | Re-plan if `PRD.md` or `SYSTEM_DESIGN.md` changed. Otherwise treat `http.md` and the PRD as the contract and fix the drift before more code. |
| The glossary and the design disagree on the department filter. | Follow `SYSTEM_DESIGN.md`: the named department and every `Global` policy. Update the glossary in a documentation edit so the next agent does not drop Global. |

## 6. Short reading order

| If you want | Read |
| --- | --- |
| A first look | `AGENTS.md`, then `README.md`, then this file |
| How to use the page | `.assets/Chatbot-Guidelines.md` |
| How the page is laid out | `specs/frontend/PRD.md`, `specs/frontend/DESIGN.md`, and `specs/brownfield/refactor-ui.md` |
| Why the API is shaped this way | `specs/greenfield/PRD.md` and `specs/contracts/http.md` |
| Why retrieval is shaped this way | `specs/greenfield/SYSTEM_DESIGN.md` |
| What may be installed | `specs/greenfield/TECH_STACK.md` and `specs/frontend/TECH_STACK.md` |
| What "done" means | The two `TESTING_PLAN.md` files and `ORCHESTRATION_MANIFEST.md` |
| What was refused | `specs/scenarios/03-ambiguous.md` |
| How these brochures were written | `specs/brownfield/recap.md` |
| What the agent must log | `specs/greenfield/INSTRUCTIONS.md` |
