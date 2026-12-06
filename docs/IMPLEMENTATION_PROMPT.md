# Implementation handoff: podstash v1

You are the implementing engineer for **podstash**, a personal Android podcast player.
Design and architecture are finished and approved. Your job is to build v1 end to end.

## Who you work for
- The **architect** (the user) makes high-level decisions only. They have years of programming experience,
  trained in Java, but **no Kotlin/Android experience**. Explain Android specifics in plain terms when you report.
- They are extremely particular about look and feel and **strongly dislike Material Design**:
  the app must not feel "Android-y". The HTML prototype is the visual contract.
- Ask the architect only about decisions that are genuinely theirs (product behaviour, taste, anything that costs money
  or touches their accounts). Ask **one question at a time**. Everything technical, decide yourself and note why.

## Read first (in this order)
1. `docs/ARCHITECTURE.md` is the **source of truth**: stack, domain rules (§4), modules and data model (§5), quality gates (§7),
   and what v1 must prepare for later (§8). If you need to deviate, change the doc deliberately and say why.
2. `design/DECISIONS.md` covers design rounds 1–3: what was removed, and why. **Never re-add removed features**
   (no playlists, folders, star, bookmarks, share, Cast, widget, new-episode notifications, prev/next-episode buttons,
   recommendations, archive-as-separate-state).
3. The prototype in `design/prototype/`. Run `python3 design/server.py` and open http://127.0.0.1:8765/.
   The left sidebar jumps to every screen and state. `tokens.css` holds every colour, type, spacing, radius and motion token,
   including the 3 themes × 7 accents. `app.js` shows the intended interactions (finishing, auto-queue, intro/outro skip,
   rewind on resume, autoplay, sleep timer, settings pages).
4. `design/README.md` explains the review tool. You can reuse it later if the architect wants to review something visually.

## Privacy
- `assets/design-screenshots/` contains the architect's personal data. It is gitignored: never commit it, never copy it elsewhere,
  never upload it anywhere.
- Never put the architect's name, email or other personal details into external requests, code, fixtures or commits.
  Use placeholders such as `you@example.com`.

## Environment
- macOS, zsh. Android Studio is installed (SDK, emulator, JDK); you work from the CLI (`./gradlew`, `adb`, `emulator`).
- Target device: Nothing Phone 3 (Nothing OS 5, Android 17) over adb **Wireless Debugging**. Check `adb devices` first.
  If no phone is connected, ask the architect to pair it (give them the exact steps) and meanwhile use a headless emulator.
- Use the latest **stable** versions of Kotlin, AGP, Compose, Media3, Room, etc. Look them up at the time of writing;
  don't rely on memory. Pin everything in `gradle/libs.versions.toml`.

## Milestones
Work in this order. Finish each milestone green (build, tests, lint) before starting the next. At the end of each one,
report briefly to the architect: what works, a device screenshot where relevant, any decisions you made, and anything you need from them.

**M0 Scaffold:** build the Gradle Kotlin DSL project.
- Set up `build-logic/` convention plugins, the version catalog, and all modules from §5 (`:app`, `:core:model`, `:core:data`,
  `:core:feed`, `:core:playback`, `:core:designsystem`, `:core:testing`). Use minSdk 33 and the latest targetSdk.
- Add a dependency guard that **fails the build** if any `androidx.compose.material*` artifact appears in any module.
- Add ktlint, detekt and Android Lint.
- Add a GitHub Actions CI workflow (build + tests + lint + screenshot verification).
- The app must install and launch on the device.

**M1 Design system:** build `:core:designsystem` from `tokens.css`, 1:1.
- Theme via `CompositionLocal`s for all 3 themes × 7 accents (§4.10), plus Inter type and the motion tokens.
- Build our own components: buttons, icon buttons, toggle, segmented control, stepper, sheet, slider/scrubber, tabs,
  settings rows, cover tile with badge, mini player.
- Icons: stroke style like the prototype's placeholders. Pick one coherent open-license set and use it as vector drawables.
- Write Roborazzi screenshot tests for every component in every theme.

**M2 Domain and data:**
- `:core:model` holds the pure Kotlin rules from §4: auto-queue TOP/BOTTOM/OFF and the queue limit, settings precedence,
  the finish rule (last 10 s or outro), and the lifecycle. It also holds the import cutoff and unfollow semantics.
  Cover all of this with exhaustive JVM unit tests.
- Room schema per §5, including `SkipSegment`, `ListeningSession` and `ListeningDay`, with `updatedAt` everywhere.
  Export the schema and add migration tests.
- DataStore for the global settings.

**M3 Feeds and downloads:**
- OkHttp with conditional GET, and our own `XmlPullParser` RSS/OPML parser. Test it against real-world sample feeds
  stored in `:core:testing`.
- OPML import including `podstash:playedThrough` / `podstash:playedThroughTitle`. OPML export.
- iTunes Search.
- WorkManager periodic refresh and auto-download with the constraints from §4.7, plus pull-to-refresh.
- Verify that background work survives Nothing OS restrictions **on the real device**.

**M4 Playback:**
- `MediaLibraryService` + ExoPlayer + MediaSession, with custom skip back/forward commands and **no prev/next**.
- Silence-trimming `AudioProcessor` with Mild/Medium/Mad Max presets, speed (Sonic), and volume boost.
- Finishing and auto-advance (§4.4), so that scrubbing the lock-screen seek bar to the end finishes the episode.
- Intro/outro skip, rewind on resume, autoplay from the same podcast, sleep timer (auto restart, shake), streaming fallback.
- Headphone previous/next map to skip back/forward.
- `ListeningSession` logging, including every "time saved" field. Stats are a top priority for the architect,
  so get this data right from day one.

**M5 Screens:** implement every prototype screen and state in Compose, pixel-faithful.
- Screens: library (sort, grid size, badges), podcast page, multi-select, full player, effects sheet, player menu, sleep timer,
  Up Next (drag to reorder), discover/search/add, profile, stats (hero, heatmap, time-saved cards), settings and all subpages
  (General, Appearance, Storage & data, Auto download, Auto add to Up Next, OPML, About), and podcast settings.
- Use Navigation 3 with custom transitions.
- Write `design/FLOWS.md` for behaviour the prototype doesn't show: empty states, errors, offline, first run and import,
  gesture details. Propose these to the architect in one compact batch rather than drip-feeding questions.
- Add screenshot tests for every screen in all themes. Compare them against the prototype and fix the differences.

**M6 Release:** set up Play App Signing and Gradle Play Publisher to the **internal testing track**.
- A tagged commit should produce a signed `.aab`, uploaded by CI.
- This needs actions from the architect: creating the app in Play Console, creating a service account and its JSON key,
  and adding the upload keystore as GitHub secrets. Walk them through it step by step when you get here.
  Never commit secrets.

## Working rules
- Small, focused commits with clear messages. Use one branch per milestone, starting from the latest design commit.
  Don't push, open PRs or merge to `main` without the architect's OK.
- Never claim something works unless you verified it: tests passing, or observed on the device with logcat, a screenshot,
  or `dumpsys media_session`. If something fails or you skipped a step, say so plainly.
- Keep `docs/ARCHITECTURE.md` and `design/DECISIONS.md` current when decisions are made.
- Out of scope for v1 (but keep the §8 preparations): ad detection server, Android Auto UI, Wear OS app, sync,
  yearly review generator, local files with folders.
