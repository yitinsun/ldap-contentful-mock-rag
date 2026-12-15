---
name: access-rag-sdlc
description: >-
  Spec-first Spring AI RAG chatbot for PostgreSQL operational data and
  MySQL LDAP/Contentful simulations. Use when editing this repo's backend,
  frontend, specs, or when the user mentions SDD-Structure.txt or Gate 2.
disable-model-invocation: true
---

# Access RAG SDLC

Product behavior lives in `specs/greenfield/` and `specs/frontend/`. The file map is `.assets/SDD-Structure.txt`.

## Instructions

1. Read `AGENTS.md` and `.assets/SDD-Structure.txt`.
2. Read `specs/greenfield/INSTRUCTIONS.md` and `ORCHESTRATION_MANIFEST.md`.
3. Keep `specs/contracts/http.md` aligned with `PRD.md` and with `specs/domain/glossary.md`.
4. Closed choices stay in `specs/scenarios/03-ambiguous.md`.
5. Do not invent `[APPROVED: …]` in `GATE2_APPROVAL.txt`.
6. Store, then index, then chat. Do not embed on save.
7. `specs/brownfield/recap.md` does not generate Java or React.
