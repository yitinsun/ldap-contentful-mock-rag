# Access RAG chatbot — guidelines

Brochure for the person on the page and for anyone reviewing the lab. It states why the chat exists, the rules the design follows, and how to use the page. It does not add paths, ports, or model ids. Those stay in `.assets/SDD-Structure.txt` and `specs/`. The writing rules are `specs/brownfield/recap.md`.

## Contents

1. [Business purpose](#1-business-purpose)
2. [Design principles](#2-design-principles)
3. [How one turn is answered](#3-how-one-turn-is-answered)
4. [User manual](#4-user-manual)
5. [What this version does not do](#5-what-this-version-does-not-do)

## 1. Business purpose

An administrator records who someone is, which groups they belong to, and which policy applies, then asks why access was granted or denied. The assistant answers from a PostgreSQL pgvector index built from those records. It does not answer from the model's memory.

v1 is one Spring MVC service and one React page. There is no account and no second model vendor. The wire is JSON over HTTP. The server does not remember earlier turns. The page keeps the transcript on screen only.

Records are stored first. Embedding runs only when someone presses **Index into pgvector**.

### Who it is for

| Reader | What they use the lab for |
| --- | --- |
| The person on the page | Store a user, a directory person, and a policy, index them, then ask one question. |
| Someone running the lab | Start PostgreSQL, MySQL, the backend, and the page. Set `OPENAI_API_KEY` in `.env`. |
| Someone reviewing the design | Store, then index, then chat. Top 8 at similarity 0.35. One forest panel at a time. |

### What a turn does

| Action | What you get |
| --- | --- |
| Open the page | The dialogue panel, with a note to prepare source records first, and **Open store**. |
| Save a record | A parchment note: the user, the LDAP person, or the Contentful entry was saved. The lists refresh. Nothing is embedded. |
| Index | `Indexed <chunks> chunk(s): PostgreSQL <n>, LDAP <n>, Contentful <n>.` |
| Ask, backend up | Your line, then one assistant reply, citation tags, and a local time. |
| Ask, blank composer | Send stays disabled. Nothing is posted. |
| Ask or save, backend down | The error text on the panel that made the call. Switching panels does not clear the other panel. |

A blank question, if it were posted, is HTTP 400 `{"error":"Message is required"}`. The page disables Send instead of sending it. A database failure is HTTP 503 `{"error":"A database is unreachable"}`. A model failure is HTTP 503 `{"error":"The language model is unavailable"}`.

## 2. Design principles

1. **Store, then index, then ask.** Saves call `POST /api/records/users`, `POST /api/records/persons`, or `POST /api/records/entries`. Only **Index into pgvector** calls `POST /api/rag/index`. Ask calls `POST /api/chat`. No WebSocket, Server-Sent Events, or token stream.
2. **One complete reply.** The page waits for `{ "reply", "timestamp", "citations" }`. It does not render partial tokens. Citations look like `POSTGRESQL | Type: user_status`.
3. **Three stores, one index.** PostgreSQL holds operational users and the `vector_store` table. MySQL `ldap_directory` stands in for LDAP. MySQL `contentful_cms` stands in for Contentful. There is no chat-memory window and no `@Tool`.
4. **A narrow retrieval.** The top 8 chunks at similarity 0.35. When the department box is set, search keeps that department and every policy scoped `Global`.
5. **Do not fabricate.** The system prompt tells the model to use only the retrieved PostgreSQL, LDAP, and Contentful context, to say what is missing, and to cite the context tag. It must not invent a permission.
6. **Published access policies are the policy corpus.** Drafts and `onboardingGuide` entries stay in MySQL. They are not embedded.
7. **The browser calls the API directly.** `API_BASE` is `http://localhost:8080/api`. There is no Vite proxy. CORS allows `http://localhost:5173`.
8. **Spring AI `vector_store`, not a hand-built vector table.** pgvector uses HNSW and cosine distance, 1536 dimensions. The table is created on startup. Rows appear after index.
9. **One page, one panel, no account.** The page opens on the dialogue panel. **Open store** switches to the store panel. Both use the forest photograph and a centered column. There is no second route.
10. **Tests do not call OpenAI, PostgreSQL, or MySQL.** Backend tests use doubles. `mvn clean test` from `backend/` is the gate. The client has no coverage percentage.

## 3. How one turn is answered

```mermaid
flowchart TD
  ask[Typed question] --> blank{Blank?}
  blank -->|yes| disabled[Send stays disabled]
  blank -->|no| post[POST /api/chat]
  post -->|network or non-OK| down[Error on the dialogue panel]
  post --> search[Top 8 chunks at similarity 0.35]
  search --> filter{Department set?}
  filter -->|yes| keep[That department and every Global policy]
  filter -->|no| all[No metadata filter]
  keep --> chat[gpt-4o, one complete reply]
  all --> chat
  chat --> ok["200 reply, timestamp, citations"]
```

Storing a record is a separate call. The page posts the form to the matching `/api/records/*` path. That call writes PostgreSQL or MySQL and does not embed.

Indexing is a separate call. The page posts `{}` to `/api/rag/index`. The service rebuilds three sources:

| Source | What is embedded | Metadata |
| --- | --- | --- |
| `postgresql` | User profile, status, last login, app, and access level | `user_status`. `department` is copied from the directory person with the same email. |
| `ldap` | Account, email, department, OU, title, and groups | `directory_identity` and that person's department. |
| `contentful` | Published `accessPolicy` title, scope, and body | `access_policy` and `departmentScope`. |

Text is split at chunk size 500, minimum 1 character, with separators kept, then embedded with `text-embedding-3-small`. Each source is deleted and replaced.

The live models, from `specs/greenfield/TECH_STACK.md`:

| Role | Model id | Notes |
| --- | --- | --- |
| Chat | `gpt-4o` | Temperature 0. Property `OPENAI_API_KEY`. |
| Embeddings | `text-embedding-3-small` | Used when indexing and when searching. 1536 dimensions. |

Creating the vector table on startup does not embed the source rows. The first index call is what spends embedding credits.

| HTTP result | What the page shows |
| --- | --- |
| Chat 200 | The `reply` text, citation tags under it, and a short local time. |
| Chat 400 | Not sent when the question is blank. A bad department is shown as `department is invalid`. |
| Chat or save failed | The error string on the panel that made the call. A stopped backend is typically `Failed to fetch`. |
| Save 201 | `Saved the PostgreSQL user.`, `Saved the LDAP simulation person.`, or `Saved the Contentful simulation entry.` |
| Index 200 | `Indexed <chunks> chunk(s): PostgreSQL <n>, LDAP <n>, Contentful <n>.` |
| Index or database 503 | `A database is unreachable` or `The language model is unavailable`. |

A model or database failure during a live request may be a server error. The body must not contain `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD`.

### Where the pieces sit

```mermaid
flowchart LR
  page[Page :5173] --> api[access-rag-backend :8080]
  api --> openai[OpenAI]
  api --> pg[(PostgreSQL enterprise_db :5432)]
  api --> mysql[(MySQL simulations :3307)]
```

The page does not talk through a Vite proxy. It calls `http://localhost:8080/api`. PostgreSQL holds users, app grants, and `vector_store`. MySQL on port 3307 holds `ldap_directory` and `contentful_cms`. Java reads `OPENAI_API_KEY`, `PG_USER`, `PG_PASSWORD`, `MYSQL_USER`, and `MYSQL_PASSWORD`. Do not copy those values into notes, tickets, or the audit log. The simulation defaults stay in `TECH_STACK.md`.

## 4. User manual

### 4.1 Before you open the page

Follow `README.md` for the start commands. In short:

1. Start the containers: `postgres-pgvector` and `rag-mysql-sim`.
2. Copy `.env.example` to `.env` and set `OPENAI_API_KEY` there. `.env` is not committed. Do not paste the key, `PG_PASSWORD`, or `MYSQL_PASSWORD` into chat, the audit log, or this file.
3. From `backend/`, start the service with `mvn spring-boot:run`. Wait until the log says `Started AccessRagApplication`. Leave `OPENAI_API_KEY` unset in that process if it would be empty. An empty process variable overrides `.env`.
4. From `frontend/`, run `npm install` once if `node_modules` is missing, then `npm run dev`.
5. Open `http://localhost:5173`. Do not use `http://127.0.0.1:5173`. CORS allows the `localhost` origin only.

Stop the backend and the Vite process with Ctrl+C in their terminals. Stopping them does not stop the database containers.

### 4.2 How the screen is organized

One panel at a time, on a sunlit forest photograph. No login wall. The content sits in a centered column. The photograph fills the viewport behind it.

**Dialogue panel**, which opens first:

1. Header: title `Access assistant`, the line `Spring AI · PostgreSQL pgvector · grounded answers`, and **Open store**.
2. A parchment note: `Prepare source records first. Store them, then index, before you ask.`
3. A transcript. The first assistant line is `Store operational, directory, and policy records first. Then index them into PostgreSQL. After that, ask why someone can or cannot reach an application.` Your lines are teal and sit on the right. Assistant lines are parchment and sit on the left. Citation tags sit under the reply. Each line shows a short local time.
4. A parchment composer. Department placeholder: `Optional department filter, for example Marketing`. Question placeholder: `Ask why access was granted or denied…`. **Send** is disabled when the question is blank or a request is in flight. The department box does not enable Send.

**Store panel**, after **Open store**:

1. Header: `Source records`, and **Back to the assistant**.
2. Three parchment cards: `PostgreSQL · users and app access`, `MySQL · LDAP simulation`, and `MySQL · Contentful simulation`. Each card ends with **Save record**.
3. A count line, the save note, and **Index into pgvector**. While indexing, the button reads `Indexing…`.
4. Three lists: PostgreSQL, LDAP simulation, and Contentful simulation. The page loads these lists on startup.

### 4.3 Storing records

1. Press **Open store**.
2. Save a PostgreSQL user: user id, email, status, optional last login as ISO-8601, and an app name with an access level. Set both app fields or leave both blank.
3. Save an LDAP person: sAMAccountName, email, department, title, OU name, and comma-separated groups. Use the same email as the PostgreSQL user when they are the same person. Indexing copies that department onto the user chunk.
4. Save a Contentful entry. `accessPolicy` plus **Published** is what the index will embed. An `onboardingGuide` is stored and listed, and it is left out of the index.
5. Each save refreshes the lists. It does not call the embedding model.

### 4.4 Indexing

1. Stay on the store panel.
2. Press **Index into pgvector**.
3. The note shows the three chunk counts. Run index again after you correct a source row. The previous chunks for that source are replaced.

### 4.5 Asking

1. Press **Back to the assistant**.
2. Type a complete question. A department is optional. `Marketing` keeps Marketing records and every Global policy. A blank department searches without that filter.
3. Press Send.
4. While the request is in flight the transcript shows `Searching pgvector and writing a grounded answer…`.
5. The assistant bubble then shows the reply and the citation tags.

The server does not use the previous question. Ask a complete question each time. The transcript on the page is only local.

### 4.6 When the page looks stuck

| What you see | What to do |
| --- | --- |
| `Failed to fetch` on the dialogue or store panel | Start the backend, then try that panel again. The other panel keeps its own note and the transcript. |
| `A database is unreachable` | Start `postgres-pgvector` and `rag-mysql-sim`. MySQL is on port 3307. |
| `The language model is unavailable` | Confirm `.env` has `OPENAI_API_KEY` and that Maven was started from `backend/` without an empty `OPENAI_API_KEY` in the process. Do not print the key. |
| `department is invalid` | Use letters, digits, spaces, `.`, `_`, or `-`, at most 64 characters, or clear the box. |
| Save says a field is required | Fill that field and save again. The error string is the one in `specs/contracts/http.md`. |
| The answer misses a user grant when a department is set | The user email and the directory email must match, and you must index after that match exists. A user with no directory person has no department metadata. |
| An old email or an old policy title is still in the answer | Correct the source row, restart the backend if Java changed, then index again. |
| Port 8080 already in use | Stop the backend that is already listening, then start one process. |
| The page was opened at `127.0.0.1` | Use `http://localhost:5173` so the origin matches CORS. |

## 5. What this version does not do

- No login, no accounts, and no Spring Security.
- No WebSocket, Server-Sent Events, token streaming, or voice.
- No chat memory and no `@Tool`.
- No second model vendor. The live chat model stays `gpt-4o`.
- No Redis, no live LDAP, no Contentful SDK, and no ONNX cross-encoder.
- No embedding inside a save. Onboarding guides are stored and not indexed.
- No numeric latency gate. Retrieval width is the control: top 8 at similarity 0.35.
- No application image. Port 8080 is the Maven process. The database containers are `postgres-pgvector` and `rag-mysql-sim`.

Paths and fields: `specs/contracts/http.md`. Page behavior: `specs/frontend/PRD.md`, `specs/frontend/DESIGN.md`, and `specs/brownfield/refactor-ui.md`.
