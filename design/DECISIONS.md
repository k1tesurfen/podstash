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
| `profile.row.files` | Better local files: add files, sort into folders, folders appear as coloured letter tiles in the library | Recorded as a future feature; details to be discussed during implementation |

### Behaviour decisions (from notes)
- Unsubscribing deletes all downloaded files of that podcast and forgets the feed.

### Added this round
- Settings screen (from the architect's Pocket Casts screenshots), ready for review.
