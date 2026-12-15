# Brownfield: one panel at a time

Documentation only. Do not change Java or `specs/contracts/http.md`. The client still has no new route. Switching panels is state on the existing page.

The page follows this layout. `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md` describe the same screen.

## Layout

1. The main page shows one panel. It does not show the store panel and the dialogue panel together.
2. The main page opens on the dialogue panel only. That panel tells the user to prepare source records first, and it offers a control that switches to the store panel immediately.
3. The store panel uses the dialogue panel's style: the forest photograph, the parchment composer, and the teal and parchment colors. It does not keep the umber book column.
4. The dialogue panel uses the same centered column as the store panel (`max-w-3xl`). The forest photograph still fills the viewport behind that column.

## Behavior that stays

Saving still calls only `POST /api/records/*`. The index button stays on the store panel and is still the only control that calls `POST /api/rag/index`. Asking still calls `POST /api/chat`. Citations still render under the assistant reply. The page still loads the three lists on startup.
