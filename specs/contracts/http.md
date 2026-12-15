# HTTP contract: `/api`

Port **8080**. JSON bodies, `Content-Type: application/json`. The same paths and fields are in `specs/greenfield/PRD.md`. The file map is `.assets/SDD-Structure.txt`.

CORS: origin `http://localhost:5173`, mapping `/api/**`, methods `GET`, `POST`, `OPTIONS`.

No WebSocket, no SSE, no token stream.

Store calls do not embed. `POST /api/rag/index` is the only call that embeds. `POST /api/chat` reads the vector index and does not write source rows.

## 1. Records

### 1.1 `GET /api/records/users`

**200** array of `{ "userId", "email", "status", "lastLogin", "appName", "accessLevel" }`. `lastLogin`, `appName`, and `accessLevel` may be null.

### 1.2 `POST /api/records/users`

```json
{ "userId": 42, "email": "jdoe@example.com", "status": "Active", "lastLogin": "2026-12-01T09:00:00Z", "appName": "Basic CRM", "accessLevel": "Level 1" }
```

| Field | Rule |
| --- | --- |
| `userId` | Required positive number. Else **400** `{"error":"userId must be a positive number"}`. |
| `email` | Required, must contain `@`. Else **400** `{"error":"email is required"}`. |
| `status` | Required non-blank. Else **400** `{"error":"status is required"}`. |
| `lastLogin` | Optional ISO-8601. Invalid → **400** `{"error":"lastLogin must be an ISO-8601 timestamp"}`. |
| `appName`, `accessLevel` | Both set or both blank. Else **400** `{"error":"appName and accessLevel must both be set"}`. |

**201** returns the stored user object. Upserts `users` and, when an app is set, replaces that user's grant for that app name.

### 1.3 `GET /api/records/persons`

**200** array of `{ "samAccountName", "email", "department", "title", "ouName", "groups" }`. `groups` is an array of strings.

### 1.4 `POST /api/records/persons`

```json
{ "samAccountName": "jdoe", "email": "jdoe@example.com", "department": "Marketing", "title": "Marketing Specialist", "ouName": "Marketing", "groups": ["SG-Marketing-Users"] }
```

| Field | Rule |
| --- | --- |
| `samAccountName` | Required `[A-Za-z0-9_-]{1,128}`. Else **400** `{"error":"samAccountName is required"}`. |
| `email` | Same rule as users. |
| `department` | Required. Else **400** `{"error":"department is required"}`. |
| `ouName` | Optional. Blank uses `department`. |
| `groups` | Optional names, same character rule. A bad name → **400** `{"error":"groups must be simple names"}`. |

**201** returns the stored person. Replaces that person's group memberships.

### 1.5 `GET /api/records/entries`

**200** array of `{ "id", "contentType", "title", "body", "departmentScope", "published" }` from `contentful_cms.entries`.

### 1.6 `POST /api/records/entries`

```json
{ "id": "policy-finance", "contentType": "accessPolicy", "title": "Finance Policy", "body": "Need SG-Finance-Read.", "departmentScope": "Global", "published": true }
```

| Field | Rule |
| --- | --- |
| `id` | Required simple name. Else **400** `{"error":"id is required"}`. |
| `contentType` | Required `[A-Za-z][A-Za-z0-9]{0,63}`. Else **400** `{"error":"contentType is required"}`. |
| `title` | Required. Else **400** `{"error":"title is required"}`. |
| `body` | Required. Else **400** `{"error":"body is required"}`. |
| `departmentScope` | Required. Else **400** `{"error":"departmentScope is required"}`. |
| `published` | Optional. Missing means `true`. |

**201** returns the stored entry.

### 1.7 Database down

Any record call that cannot reach PostgreSQL or MySQL → **503** `{"error":"A database is unreachable"}`.

## 2. RAG

### 2.1 `POST /api/rag/index`

Empty JSON object. Reads the three stores, rebuilds pgvector documents for sources `postgresql`, `ldap`, and `contentful`, and does not write source tables.

**200**

```json
{ "chunks": 4, "postgresql": 2, "ldap": 1, "contentful": 1 }
```

Only published `accessPolicy` entries are indexed. Onboarding guides stay in MySQL and are not embedded.

Model or embedding failure → **503** `{"error":"The language model is unavailable"}`.

### 2.2 `POST /api/chat`

```json
{ "message": "Why was Jane denied?", "department": "Marketing" }
```

| Field | Rule |
| --- | --- |
| `message` | Required non-blank. Else **400** `{"error":"Message is required"}`. |
| `department` | Optional. Blank means no metadata filter. If set, it must match `[\\p{L}0-9 ._-]{1,64}`. Else **400** `{"error":"department is invalid"}`. |

**200**

```json
{ "reply": "...", "timestamp": "2026-12-13T02:00:00Z", "citations": ["LDAP | Type: directory_identity"] }
```

`timestamp` is ISO-8601 from `Instant.now()`. `citations` lists distinct `SOURCE | Type: data_type` tags from the retrieved documents. There is no conversation id and no token stream.

Model failure → **503** `{"error":"The language model is unavailable"}`.

## 3. Orders that must hold

1. Saving a record does not call the embedding model.
2. A blank `message` does not call the chat model.
3. Response bodies must not contain `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD`.
