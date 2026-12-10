# Flows the prototype doesn't show

Written during M5. Each item says what the app does **now**. Items marked **❓** are proposals or deviations
from the prototype that need the architect's yes/no; everything else follows the prototype or a recorded decision.

## 1. First run and import
- **Empty library:** "No podcasts yet · Search for podcasts or import an OPML file on the Discover tab" with a **Discover** button. No onboarding screens.
- **Import OPML:** Discover → *Import OPML*, or Settings → *Import & export OPML* (file or URL). The row shows "Importing 3 of 24…" while running; a toast summarises: "Imported 22 · 1 already followed · 1 failed".
- **Back catalogue:** a new subscription's older episodes stay unplayed (badge shows up to 99) but are never auto-queued or auto-downloaded. With `podstash:playedThrough` (or *Podcast settings → Played through*), everything up to that date is played.
- **Played through after import:** Podcast settings has a *Played through* row (date). Saving marks everything on or before that date as played (ARCHITECTURE §4.6: "the same cutoff can be set in the app per podcast after import"). The clickable prototype doesn't draw the row, but it is part of the agreed design; confirmed by the architect 2026-12-10.

- **Stats from Pocket Casts:** a `<podstash:stats source="Pocket Casts" asOf="2026-12-06" listened="P290DT5H" …/>` block in the OPML head imports lifetime totals. Stats shows "Includes … listened in Pocket Casts up to …". The heatmap starts with podstash.
- **Moving to another install:** Settings → OPML → Save file exports podcasts, the newest played episode per podcast and the lifetime totals; importing that file elsewhere restores them.

## 2. Empty states
| Where | Shows |
|---|---|
| Library | see above |
| Up Next | "Up Next is empty · New episodes land here by each podcast's Add to Up Next rule. You can also add episodes from a podcast page." |
| Downloads | "Nothing downloaded · New episodes download automatically (Settings → Auto download)." |
| Search | "No podcasts found" / "Searching…" |
| Stats with no listening yet | "0 minutes" and "Press play: the numbers start counting from your first episode." instead of the skin-cell fun fact |
| Nothing playing | no mini player; the full player can't be opened |

## 3. Errors and offline
- **Subscribe fails** (bad URL, server down, not a feed): toast "Couldn't add podcast: HTTP 404" (or the reason).
- **Search fails:** "Search failed. Check your connection." in place of results.
- **Refresh:** the library shows a quiet "Couldn't refresh 2 podcasts" line under the title; tapping it lists the podcasts and reasons. It disappears with the next successful refresh. (Confirmed by the architect.)
- **Offline playback:** downloaded episodes play normally. Not downloaded + streaming on → "Couldn't stream this episode" toast. Streaming off → the episode is queued for download, toast "Not downloaded yet · downloading".
- **Mobile data:** with *Warn on mobile data* on, tapping play on a non-downloaded episode asks "Stream on mobile data?" (Cancel / Stream). Auto-advance never streams on mobile data with the warning on; the next episode loads paused and is queued for download.

## 4. Destructive actions ask first
Unfollow, Delete all downloads and Clear Up Next open a small sheet with the consequence and a red confirm button.

## 5. Gestures
| Gesture | Effect |
|---|---|
| Pull down on the library | refresh all feeds (accent ring) |
| Long-press a library tile (sort = Drag & drop) | lift and reorder the grid |
| Long-press an episode row | multi-select; while selecting: Select all above / Select all / Select all below |
| Long-press an Up Next row | Remove from Up Next / Move to top / Move to bottom |
| Drag the ≡ handle in Up Next | reorder |
| Swipe the full player down | collapse it |
| Drag a sheet down / tap the scrim / Back | dismiss the sheet |
| Back with the player open | collapse the player |
| Scrub to the last 10 s (or into the outro), in the app or on the lock screen | episode finishes: marked played, file deleted, next starts |

## 6. Deviations from the prototype
1. **Discover:** today only search, *Import OPML* and pasting a feed URL. **Decided 2026-12-10: add Trending and Categories** (architect; no rush). Apple's free chart feeds make it possible: `rss.marketingtools.apple.com/api/v2/<country>/podcasts/top/…` (top per country) and `itunes.apple.com/<country>/rss/toppodcasts/genre=<id>/json` (top per category); chart entries carry Apple IDs, resolved to feed URLs via `itunes.apple.com/lookup`. Which country stores to show is still to be decided. (The earlier reason "no free charts" was wrong.)
2. **Profile:** no gift, inbox, avatar, e-mail or *Account* button (podstash has no account). The page is a "Profile" title, the three numbers (Podcasts, Days listened, Days saved) and the rows Stats, Downloads, Settings. No *Files* row: audiobooks cover local files (decided 2026-12-10). The yearly-review banner appears once the review exists (v1.x).
3. **Podcast page:** no star rating (no free source for ratings). The ⋮ menu next to episode search is modelled on Pocket Casts, see §10.
4. **Multi-select bar:** Download · Mark as played · Play next · Add to end of Up Next · ⋮ (*Select all*, *Mark as unplayed*, *Remove download*). *Archive* is left out because it would be identical to *Mark as played* (round 2: no archive state). Long-pressing a row while selecting adds everything above or below it, including it (Pocket Casts, agreed 2026-12-10). Several episodes go to Up Next oldest first.
5. **Tapping an episode row** opens the episode page (§11). The prototype only had the play button.
6. **Profile → Downloads** lists downloaded episodes (prototype row had no screen). **Decided 2026-12-10: make it like Pocket Casts** (to build): same rows as the podcast page (date, Up Next/download icons, length, play button), tap opens the episode page, long-press starts multi-select (Remove download, Mark as played, Play next, …), ⋮ → *Auto download settings*.
7. **Library search button** jumps to the Discover tab. **Decided 2026-12-10: like Pocket Casts** (to build): it opens the search with the field focused; matching followed podcasts and audiobooks appear first and instantly (offline too), then the iTunes results (already marked ✓ followed / + new).
8. **Removing a single episode from Up Next:** long-press a queue row → *Remove from Up Next* (stays unplayed and downloaded) · *Move to top* · *Move to bottom* (the first/last row hides the move that does nothing). Round 2 rejected swipe; agreed 2026-12-10.
9. **Lock screen skip icons:** plain skip back/forward arrows without seconds (architect's decision, commit ecc52b7; confirmed 2026-12-10). The seconds only appear on the in-app buttons.
10. **Speed** always uses a dot ("1.1x"), whatever the phone language (architect, 2026-12-10; the prototype showed "1,1x").

## 7. Podcast settings → Playback effects
Added after testing on the phone (architect's request, modelled on Pocket Casts): *Custom for this podcast* toggle,
Speed stepper, Trim silence toggle + Mild / Medium / Mad Max, Volume boost. Turning the toggle on copies the current
global effects; turning it off drops the podcast's own effects. Same data as the player sheet's *This podcast* switch.

## 8. Small behaviour details
- **Rewind on resume:** none after < 10 s, 3 s after < 1 min, 10 s after < 10 min, 20 s after < 1 h, 30 s after longer (also after phone calls).
- **Sleep timer:** the last 5 s fade out. Auto restart if you resume within 5 min. Shaking restarts a running or just-expired timer.
- **Playing another episode** while one is playing puts the interrupted one at the top of Up Next.
- **Started episodes stay visible:** an episode only counts as played when it ends (or you scrub into its last 10 s). Until then it stays in the podcast's list, including the one in the player: its play button carries a progress ring (pause while it plays), and an Up Next icon shows when it is queued or playing. Started episodes in Up Next show "… left" and a thin progress bar.
- **Finishing while paused** (scrub to end): the next episode starts playing.
- **Effects scope:** switching to *This podcast* copies the current global effects into the podcast; switching back to *All podcasts* drops the podcast's own effects.

## 9. Audiobooks (design/AUDIOBOOKS.md)
- **Adding:** Discover → *Add audiobook* opens the Android folder picker. One book's folder adds that book; a parent folder adds every folder inside it that contains audio (up to three levels deep). The row shows "Adding 2 of 3 · Twig im Dunkelwald · 40 %"; the result is a toast: "Added Twig im Dunkelwald", "Already added: …", "Added 3 audiobooks · 1 already added · 1 failed", "No audiobooks found in this folder". Copying continues when you leave Discover.
- **Library:** an *Audiobooks* section below the podcasts (hidden without books). Tiles have no unplayed badge: a thin accent bar along the bottom while listening, a check when finished.
- **Book page:** cover with glow, author, title, "Read by … · series number · year", progress ("3 of 13 · 3 h 50 m left" with a thin bar), the Continue button, the description (tap to expand) and every chapter in book order (played ones dimmed, the playing one in accent). Tapping a chapter: Play · Mark as played/unplayed · Mark this and earlier chapters as played. No Up Next or download actions, no multi-select.
- **Playing:** a finished chapter starts the next one ("Chapter finished · next chapter"); after the last chapter Up Next continues. Starting a book while a podcast plays puts the podcast at the top of Up Next; starting a podcast while a book plays leaves the book at its position. The player's menu says *Go to book* and has no *Remove download*; the effects sheet switches between *All audiobooks* and *This book*; the sleep timer offers *End of chapter*.
- **Book settings:** Cover (tap the cover or the *Cover* row: Android's file picker, not the photo gallery, so images in Downloads work; JPEG/PNG/WebP, copied into the book, the old cover is deleted, the tint is recomputed), Title, Author, Narrator (tap to edit), Playback effects (*Custom for this book*), Skip back/forward (defaults from Settings → Audiobooks), *Remove audiobook* (asks first; deletes the files, keeps the stats).
- **Settings → Audiobooks:** speed, trim silence, volume boost, skip back, skip forward for all books (start: 1.0×, off, off, 15 s, 30 s).
- **Storage & data use** shows "Audiobooks · 2 books · 340 MB"; *Delete all downloads* doesn't touch books.
- **Stats:** "of which 31 hours audiobooks" under the total; books count in every number and the heatmap.
- **Book page button:** *Play · Chapter 01* before starting, *Continue* once started. A finished book shows "Finished · 13 chapters" and a **Listen again** button (to build, architect 2026-12-10): it marks every chapter unplayed (back to the start) and plays chapter 1; stats keep the first listen.
- **Chapter titles** without a `podstash.json` come from the title tag (e.g. "Twig im Dunkelwald - 01"), as specified; a `chapters` list in `podstash.json` gives "Kapitel 01". (Confirmed 2026-12-10.)
- **Latest** sort orders books by when they were added (books have no release date). (Confirmed 2026-12-10.)

## 10. Podcast page ⋮ menu (agreed 2026-12-10, modelled on Pocket Casts)
The ⋮ next to *Search episodes* opens a sheet:
- **Refresh episode list:** refreshes this podcast only; toast "3 new episodes" / "No new episodes" / "Refresh failed: …".
- **Sort episodes** · current value: Newest to oldest (default) · Oldest to newest · Title (A–Z) · Title (Z–A) · Shortest to longest · Longest to shortest. Titles sort naturally ("Episode 2" before "Episode 10"); episodes without a known length go last.
- **Group episodes** · current value: None · Downloaded (sections *Downloaded* / *Not downloaded*) · Unplayed (*Unplayed* / *Played*). Each section header shows its count; empty sections are left out. No *Season* or *Starred* (architect: not needed).
- **Download all:** every unplayed episode that isn't downloaded yet. Asks first with the count and size ("About 38.2 GB", "At least …" when some sizes are unknown). Use case: download a new podcast's whole back catalogue so its ads are fixed in the files.
- **Mark all as played** (Pocket Casts' *Archive all*; podstash has no archive state): asks first, red confirm.

Sort and group are remembered per podcast (schema v4) and travel in the OPML export as `podstash:episodeSort` / `podstash:episodeGroup` (only when not the default). Search and *Show/Hide played* apply before sorting. Books keep their chapter order and have no ⋮ menu.

## 11. Episode page (agreed 2026-12-10, modelled on Pocket Casts)
Opened by tapping an episode row. Artwork with the podcast's glow, title, podcast name (tap: back to / open the podcast page), date · length ("39m left" once started, "Played" when played), a big play/pause button, then four actions:
- **Download** shows the size (47 MB); then *Queued* / *Downloading* (tap cancels) / *Downloaded* (tap removes the file, toast).
- **Up Next** asks *Play next* or *Play last*; when queued it reads *In Up Next* and a tap removes it.
- **Mark played** / **Played** (tap marks unplayed).
- **Played up to here:** marks this and all older episodes as played.

Below: the show notes with tappable links (open in the browser). Plain-text notes get their bare URLs linked; paragraphs keep a blank line between them. The player's *Details* tab uses the same notes view. No transcript yet (v2, with the ad-detection server).

