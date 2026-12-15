# Instructions

1. Read `.assets/SDD-Structure.txt`, this file, and `ORCHESTRATION_MANIFEST.md`.
2. Keep `specs/contracts/http.md` and `specs/greenfield/PRD.md` on the same paths and error strings.
3. Do not invent a `GATE2_APPROVAL.txt` signature. A change to those paths or error strings waits for a human line `[APPROVED: …]`.
4. Repair failing tests in code. Never `@Disabled`. Stop after three failed repairs.
5. Append `SDLC_AUDIT_LOG.json` when behavior changes. Update `SDLC_METRICS.json` only from a real `mvn clean test` Jacoco CSV. Do not invent the ratio.
6. Do not copy `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD` values into the log or metrics.
