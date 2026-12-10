# Design decisions log

Every review round, summarised after it has been applied to the prototype.
`feedback/feedback.json` only holds open items; this file is the permanent record.

## Round 1 (2026-12-06)

### Removed
| Element | Architect's reasoning |
|---|---|
| Cast buttons everywhere (`library.cast`, `podcast.cast`, `media.cast`) | Never casts |
| New folder (`library.newFolder`), Add to folder (`podcast.folder`) | All podcasts are top level; the cover grid is enough to find them |
| **Playlists tab and screen** (`nav.tab.playlists`, `screen.playlists`) | Only the Up Next queue is used; auto-generated playlists are not needed. Downloaded state is already visible on the podcast page |
| Share (`player.share`, `podcast.share`) | Not useful |
| Star / starred (`player.star`, `media.star`, `profile.row.starred`) | Never stars episodes |
| Bookmarks (`player.tab.bookmarks`, `podcast.tab.bookmarks`) | Never used |
| "You might like" (`podcast.tab.similar`) | Not needed |
| New-episode notifications (`podcast.notifications`) | Auto-queue is the notification: new episodes just appear in the queue |
| Lock-screen speed toggle (`media.speed`) | Would unlock and use the app instead |
| Shuffle queue (`upnext.shuffle`) | Not needed |

With only the Episodes tab left, the podcast page's tab row was replaced by a plain "Episodes" heading.

### Comments → outcome
| Element | Comment | Outcome |
|---|---|---|
| `media.play` | Move play/pause into the bottom row to give the title more room | **Not possible:** Android draws the media card itself; apps choose *which* actions appear, not their layout. Play/pause always takes the big slot. Removing star/speed/cast already frees the bottom row |
| `profile.banner` | Wants a yearly review ("Playback 2026") generator | Added to ARCHITECTURE as a planned feature. Listening events are logged from day one so it can be generated later |
| `profile.row.stats` | Statistics are very important | Stats screen redesigned (hero total, heatmap with month/weekday labels, "time saved by" cards, total). Event-level logging added to the data model |
| `profile.row.files` | Better local files: add files, sort into folders, folders appear as coloured letter tiles in the library | Recorded as a future feature. **Dropped 2026-12-10:** the audiobook feature covers it (architect). Music from the home NAS in its own tab is an idea for v3+ |

### Behaviour decisions (from notes)
- Unsubscribing deletes all downloaded files of that podcast and forgets the feed.

### Added this round
- Settings screen (from the architect's Pocket Casts screenshots), ready for review.

## Round 2 (2026-12-06)

Source: the architect's Pocket Casts screenshots (library ⋮ menu, podcast settings, all settings subpages, player ⋮ menu) and two review notes.

### Review notes → outcome
| Element | Note | Outcome |
|---|---|---|
| `settings.notifications` | Never wants notifications from the app | **Removed.** Android requires one notification while audio plays (that *is* the lock-screen player), and long downloads may show a quiet progress notice. Neither is configurable, so the settings page is gone |
| `podcast.subscribed` | Subscribed + settings row wastes space | Both moved into the header, top right, in line with the back button. The settings gear opens the new podcast settings page |

### Taken into v1
- **Podcast settings page:** auto download, Add to Up Next (Top / Bottom / Off), playback effects summary, skip back/forward override, **skip intro / skip outro**, Unfollow.
- **Library ⋮ menu:** sort (drag & drop / name / latest episode), layout (large grid / small grid; **no list**, the architect never uses it), unplayed badges on/off.
- **Player ⋮ menu:** go to podcast, mark as played, remove download.
- **Sleep timer:** 5–60 min or end of episode; auto restart (resume within 5 min) and shake to restart.
- **Settings → General:** skip defaults; rewind on resume; autoplay from the same podcast when Up Next is empty; speed-adjusted remaining time; keep screen awake; open player automatically.
- **Settings → Storage & data:** usage, delete all downloads, stream episodes that aren't downloaded, warn on mobile data.
- **Settings → Auto download:** new episodes, only on unmetered Wi-Fi, only when enough storage is free.
- **Settings → Auto add to Up Next:** queue limit, behaviour at the limit, overview of every podcast's Top / Bottom / Off rule.
- **Settings → OPML:** import from file or URL, export to file.

### Left out
| Item | Why |
|---|---|
| ~~Appearance~~ | *Reversed in round 3: themes and accent colours are back (app icons and artwork options stay out)* |
| Auto archive | In podstash, played = archived = file deleted; there is no separate archive state |
| Headphone controls page | Previous/next on headphones always mean skip back/forward (there is no episode skipping) |
| Advanced (sync on metered, cache playing episode, seek accuracy) | Implementation details, not user settings |
| Restore from local history, Privacy | No account, no sync, no analytics |
| Episode grouping, row action, Up Next swipe, audio-only, "fix downloads", SD storage, email export, refresh artwork | Not needed |
| Only when charging, keep N latest per podcast, auto-download on follow, transcripts | Not chosen by the architect |
| Player "Archive" action | Same as Mark as played in podstash |

## Round 3 (2026-12-06)

The architect had no changes to round 2. New request: bring Appearance back.

### Added
- **Settings → Appearance** with three themes:
  - **Dark:** the default dark grey look.
  - **Extra dark:** true black backgrounds and a black player, for AMOLED battery saving.
  - **Light**
- **Accent colour** from a curated list: Sky (default), Teal, Green, Amber, Orange, Pink, Violet.
  - Every accent has two shades: a bright one for the dark themes and a deep one for Light.
  - Each shade passes WCAG AA (≥ 4.5:1) on every surface of its theme and under its on-accent text colour.
  - Coral/red is deliberately not offered, so that destructive actions (Unfollow, Delete) stay recognisable.
- Accent-derived colours follow automatically: toggles, selection, heatmap levels and play buttons.
- Not included: app icon choice, artwork options, following Android's light/dark setting (the architect asked for an explicit choice of one of three).
