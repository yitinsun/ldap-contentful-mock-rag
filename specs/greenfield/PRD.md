# PRD: Access RAG chatbot

The file map is `.assets/SDD-Structure.txt`. Paths and JSON fields match `specs/contracts/http.md`. Words match `specs/domain/glossary.md`.

## Problem

An administrator needs to record who someone is, which groups they belong to, and which policy applies, then ask why access was granted or denied. The answer must come from those records, not from the model's memory.

## v1 behavior

1. Store a PostgreSQL user, an LDAP-simulation person, and a Contentful-simulation entry through the UI and the record APIs. Those calls do not embed.
2. Index the stored rows into PostgreSQL pgvector. Published `accessPolicy` entries are included. Drafts and other content types are not.
3. Ask a question. The reply uses only retrieved context and cites `SOURCE | Type: data_type`.

## Out of v1

Live LDAP, the Contentful Delivery API, an ONNX cross-encoder, chat memory, WebSocket, SSE, Spring Security, and a second model provider. Those choices are recorded in `specs/scenarios/03-ambiguous.md`.
