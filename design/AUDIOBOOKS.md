# Audiobooks (local files)

Agreed with the architect on 2026-12-06 (question by question). Replaces the "local files with folders" placeholder
in ARCHITECTURE.md §8.

## Decisions by the architect
| Topic | Decision |
|---|---|
| Placement | Own **Audiobooks** section below the podcasts in the Podcasts tab, same tiles. No fifth tab. The section is hidden while there are no audiobooks |
| Adding | **Discover → Add audiobook**, next to *Import OPML*. No permanent plus tile |
| Picking | Android folder picker: pick **one book's folder**, or a **parent folder** to add every book folder inside it. Books already added are skipped; a progress row shows the copying |
| Storage | Files are **copied into podstash's storage**; the originals can be deleted afterwards |
| After listening | Finished chapters are marked played but **files are kept** until the book is removed (book settings → Remove audiobook) |
| What plays next | A book always continues with its **next chapter**, regardless of Up Next. Chapters are never added to Up Next. After the last chapter, Up Next continues |
| Book page | Same look as a podcast page (cover + glow, author, narrator, description) plus **overall progress** ("3 of 13 · 2 h 40 m left") and a **Continue · Kapitel 04** button. Chapters in book order, played ones dimmed |
| Metadata | **MP3 tags** (album → title, artist → author, composer → narrator, track → order, comment → description, date → year) and **cover.jpg/png**; an optional **podstash.json** in the folder overrides any value. Title, author and narrator can also be edited in the app |
| Series | **One tile per book** (e.g. 10 Klippenland tiles), ordered by series and number by default |
| Tile | Cover with a thin **progress bar** along the bottom while listening; a **check badge** when finished; nothing when not started |
| Playback settings | **Separate audiobook defaults** (Settings → Audiobooks), starting gentle: 1.0×, trim silence off, volume boost off, skip back 15 s, skip forward 30 s. Each book can override them like a podcast ("Custom for this book") |
| Stats | Audiobook listening **counts** in totals, heatmap and time saved; Stats shows the split ("of which 31 hours audiobooks") |
| Order | Follows the library **⋮ sort** (Drag & drop / Name / Latest) like the podcasts |
| Finished books | Tile **stays in place** with the check |
| Migration to the Play version | **None**: audiobooks are tried out in the test build and set up again in the Play version |

## Decided by the implementer (within those rules)
- **podstash.json** (all fields optional):
  ```json
  {
    "title": "Twig im Dunkelwald",
    "series": "Die Klippenland-Chroniken",
    "number": 1,
    "author": "Paul Stewart, Chris Riddell",
    "narrator": "Volker Niederfahrenhorst",
    "description": "…",
    "year": 2003,
    "chapters": ["Kapitel 01", "Kapitel 02"]
  }
  ```
  `chapters` names the files in track order; missing entries fall back to the tag title or file name.
- **Chapter order:** track tag, else natural sort of the file names ("2" before "10"). Supported audio: mp3, m4a/m4b, aac, ogg/opus, flac.
- **Cover:** `cover.*`, `folder.*`, `front.*` or the only image in the folder; else the cover embedded in the first MP3; else the title placeholder tile.
- **Interrupting:** starting a book while a podcast plays puts the podcast at the top of Up Next (same rule as episodes), and vice versa the book simply waits at its position.
- **Sleep timer:** "End of episode" means end of chapter while a book plays.
- **Lock screen / mini player:** title "Kapitel 04", subtitle "Twig im Dunkelwald".
- **Stable ids:** a book's id is a hash of title + author, so adding the same folder twice is detected.
- **Schema v3:** books are stored as podcasts of kind `AUDIOBOOK` (no feed URL, local files), chapters as episodes with a chapter number. Reusing the tables keeps playback, stats, effects and the library code shared.
