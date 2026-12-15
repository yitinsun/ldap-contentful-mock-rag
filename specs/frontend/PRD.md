# Frontend PRD

The client speaks only `specs/contracts/http.md`. The file map is `.assets/SDD-Structure.txt`.

## Screens

One page, one panel at a time. The page opens on the dialogue panel. Switching panels does not add a route and does not drop the other panel's state. See `specs/brownfield/refactor-ui.md`.

1. **Dialogue**. Tells the user to prepare source records first and offers an immediate switch to the store panel. `POST /api/chat` sends the question and an optional department. The transcript shows the reply and citation tags.
2. **Store**. Same forest style as the dialogue panel. Forms for a PostgreSQL user, an LDAP-simulation person, and a Contentful-simulation entry. Saving calls the matching `POST /api/records/*` and refreshes the three lists. It does not index.
3. **Index**. One button, `POST /api/rag/index`, shown on the store panel. It reports chunk counts.

The page loads the three lists on startup.
