# Frontend checks

No coverage percentage. `npm run build` in `frontend/` must pass (`tsc -b` and Vite).

Manual, against a running backend:

1. Save a user, a person, and an entry. Each list updates. No index call is made by the save buttons.
2. Index. The note shows PostgreSQL, LDAP, and Contentful chunk counts.
3. Ask a question. The assistant bubble is parchment and the user bubble is teal. Citations render under the reply when the index returned documents.
4. A stopped backend shows the error text on the panel that made the call. Switching panels does not clear the other panel.
