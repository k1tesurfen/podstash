# podstash design

The visual and interaction source of truth for the app (see `docs/ARCHITECTURE.md` §6).

```
design/
  server.py            local review server (Python stdlib, no deps)
  prototype/           clickable HTML prototype
    index.html         phone frame + screen switcher
    tokens.css         design tokens (mirrored into :core:designsystem)
    app.css, app.js    screens and interactions
    icons.js           placeholder icon set
  review/              review overlay (generic, works on any page that loads it)
  feedback/
    feedback.json      review decisions, machine readable (read by the agent)
    feedback.md        same, human readable (generated)
```

## Run

```sh
python3 design/server.py          # → http://127.0.0.1:8765/
```

## Review workflow (architect)

1. Click through the prototype like the real app. The left sidebar jumps directly to each screen/state.
2. Press **R** (or "Review: off" bottom-left) to enter review mode. The app stops reacting to clicks;
   hovering highlights reviewable elements.
3. Click an element → **Remove** or **Comment only**, with an optional note
   ("never used", "make this bigger", "move to settings", …).
   "Select parent" widens the selection to the enclosing element (e.g. the whole toolbar).
4. Removed elements disappear immediately. **H** shows them again (dashed red) so you can restore them.
   "Decisions" lists everything with a Restore button.
5. A green dot means decisions are being saved to `design/feedback/`. A red dot means the server
   isn't running and decisions only live in the browser.

Repeated elements share one id (e.g. `library.badge`, `episode.play`), so a decision applies to all of them.

## Contract (agent)

- Every reviewable element has `data-id="<screen>.<element>"` (stable, never renamed casually) and `data-label`.
- After a review round, the agent reads `feedback/feedback.json`, applies each decision to the prototype source
  (actually deleting removed elements, acting on comments), and then removes the applied entries from the
  file, so `feedback.json` only ever holds open items.
- Decisions that affect behaviour (not just looks) are also written into `FLOWS.md` / `docs/ARCHITECTURE.md`.
