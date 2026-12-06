/*
 * podstash clickable prototype.
 * Every reviewable element carries data-id (stable, "screen.element") and data-label (human readable).
 * Repeated elements share one data-id on purpose: removing it removes all of them.
 */

// ---------------------------------------------------------------- data
const PODCASTS = [
  { id: "zeit-verbrechen", title: "Zeit Verbrechen", author: "DIE ZEIT", category: "True Crime", hue: 14, unplayed: 2 },
  { id: "echoes", title: "Echoes of History", author: "Ubisoft", category: "History", hue: 340, unplayed: 1 },
  { id: "darknet", title: "Darknet Diaries", author: "Jack Rhysider", category: "Technology", hue: 2, unplayed: 0 },
  { id: "ancients", title: "The Ancients", author: "History Hit", category: "History", hue: 178, unplayed: 99 },
  { id: "problem-squared", title: "A Problem Squared", author: "Bec Hill & Matt Parker", category: "Comedy", hue: 188, unplayed: 1, skipBack: 15, skipFwd: 45 },
  { id: "buried-bones", title: "Buried Bones", author: "Kate Winkler Dawson", category: "True Crime", hue: 22, unplayed: 1 },
  { id: "hacker-fed", title: "Hacker and the Fed", author: "Chris Tarbell", category: "Technology", hue: 196, unplayed: 0 },
  { id: "more-or-less", title: "More or Less", author: "BBC Radio 4", category: "Society & Culture", hue: 214, unplayed: 99 },
  { id: "secret-podcast", title: "Matt & Shane's Secret Podcast", author: "Matt & Shane", category: "Comedy", hue: 40, unplayed: 2 },
  { id: "ymh", title: "Your Mom's House", author: "YMH Studios", category: "Comedy", hue: 52, unplayed: 0 },
  { id: "cautionary", title: "Cautionary Tales", author: "Tim Harford", category: "Society & Culture", hue: 30, unplayed: 2 },
  { id: "darwin", title: "Darwin gefällt das", author: "Kugel und Niere", category: "Science", hue: 285, unplayed: 1 },
  { id: "nachrichten", title: "Die Nachrichten", author: "tagesschau", category: "News", hue: 212, unplayed: 3, autoQueue: "TOP" },
  { id: "99pi", title: "99% Invisible", author: "SiriusXM", category: "Design", hue: 56, unplayed: 99 },
  { id: "hardcore-history", title: "Hardcore History", author: "Dan Carlin", category: "History", hue: 350, unplayed: 6 },
  { id: "huberman", title: "Huberman Lab", author: "Scicomm Media", category: "Health", hue: 208, unplayed: 99 },
  { id: "hidden-brain", title: "Hidden Brain", author: "Hidden Brain Media", category: "Science", hue: 226, unplayed: 99 },
  { id: "13-minutes", title: "13 Minutes Presents", author: "BBC World Service", category: "History", hue: 6, unplayed: 6 },
  { id: "syntax", title: "Syntax", author: "Wes Bos & Scott Tolinski", category: "Technology", hue: 46, unplayed: 99 },
  { id: "click-here", title: "Click Here", author: "Recorded Future News", category: "Technology", hue: 194, unplayed: 99 },
  { id: "what-the-hack", title: "What the Hack?", author: "Adam Levin", category: "Technology", hue: 232, unplayed: 99 },
  { id: "twig", title: "Twig im Dunkelwald", author: "Patmos", category: "Kids", hue: 44, unplayed: 0 },
  { id: "assassins", title: "Assassins", author: "ABC", category: "History", hue: 0, unplayed: 2 },
  { id: "rest-is-science", title: "The Rest Is Science", author: "Goalhanger", category: "Science", hue: 34, unplayed: 0 },
];
const podById = Object.fromEntries(PODCASTS.map((p) => [p.id, p]));

const TITLE_POOL = [
  "The one where everything went wrong", "A short history of almost nothing", "Listener questions, part two",
  "Behind the scenes", "The long road back", "What we got wrong", "An unexpected visitor", "Numbers that lie",
  "The archive tapes", "Season finale", "Live from the studio", "A conversation with the experts",
];
const MOL_TITLES = [
  "Finding Mexico City's real death toll", "Explaining maths without Numbers", "The medical trial that changed everything",
  "Wales jab success, Eurovision and living with your parents", "The Seaspiracy “virtually empty ocean” claim",
];

const EPISODES = {};
let epSeq = 0;
function addEp(pid, title, daysAgo, dur, extra = {}) {
  const id = `e${++epSeq}`;
  const d = new Date(2026, 11, 6 - daysAgo);
  EPISODES[id] = { id, pid, title, date: d, dur, pos: 0, played: false, downloaded: true, starred: false, ...extra };
  return id;
}
for (const p of PODCASTS) {
  const titles = p.id === "more-or-less" ? [...MOL_TITLES, ...TITLE_POOL] : TITLE_POOL;
  const n = p.id === "nachrichten" ? 0 : 10;
  for (let i = 0; i < n; i++) {
    const played = i >= Math.min(p.unplayed, 4) && i > 0;
    addEp(p.id, (p.id === "more-or-less" ? "" : `${120 - i}: `) + titles[i % titles.length], 4 + i * 7, 900 + ((i * 731) % 3000), { played, downloaded: !played });
  }
}
const news = [3, 2, 1].map((ago) => addEp("nachrichten", `Die Nachrichten vom ${6 - ago}. Dezember`, ago, 840 + ago * 30));
const nowId = addEp("problem-squared", "148 = Cypher Doubles and Sticker Troubles", 2, 3413, { pos: 1075 });
const pick = (pid, i = 0) => Object.values(EPISODES).filter((e) => e.pid === pid && !e.played && e.id !== nowId)[i]?.id;

// ---------------------------------------------------------------- state
const state = {
  stack: [{ screen: "library" }],
  playerOpen: false,
  playerTab: "playing",
  effectsOpen: false,
  effectsScope: "this",
  lock: false,
  nowId,
  playing: false,
  queue: [...news, pick("cautionary"), pick("zeit-verbrechen"), pick("hardcore-history"), pick("more-or-less"), pick("syntax"), pick("99pi"), pick("buried-bones"), pick("darwin")].filter(Boolean),
  selectMode: false,
  selected: new Set(),
  showPlayed: false,
  effects: { global: { speed: 1.0, trimOn: true, trim: "mild", boost: true }, perPodcast: { "problem-squared": { speed: 1.1, trimOn: true, trim: "mild", boost: true } } },
  toast: null,
};
const current = () => state.stack[state.stack.length - 1];
const now = () => EPISODES[state.nowId];
const fx = (pid) => state.effects.perPodcast[pid] || state.effects.global;
const skipBackOf = (pid) => podById[pid]?.skipBack ?? 10;
const skipFwdOf = (pid) => podById[pid]?.skipFwd ?? 30;

// ---------------------------------------------------------------- helpers
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
const fmt = (s) => { s = Math.max(0, Math.round(s)); const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), x = s % 60; return (h ? `${h}:${String(m).padStart(2, "0")}` : `${m}`) + `:${String(x).padStart(2, "0")}`; };
const mins = (s) => (s >= 3600 ? `${Math.floor(s / 3600)}h ${Math.round((s % 3600) / 60)}m` : `${Math.round(s / 60)}m`);
const dateStr = (d) => d.toLocaleDateString("en-GB", { day: "numeric", month: "short", year: "numeric" }).toUpperCase();
const R = (id, label) => `data-id="${id}" data-label="${esc(label)}"`;
const art = (p, cls = "") => `<div class="art ${cls}" style="--h:${p.hue}"><span>${esc(p.title)}</span></div>`;
const iconBtn = (name, id, label, action = "noop", extra = "") => `<button class="iconbtn" ${R(id, label)} data-action="${action}" data-msg="${esc(label)}" ${extra}>${icon(name)}</button>`;

// ---------------------------------------------------------------- screens
function library() {
  return `
  <div class="scroll" data-scroll="library">
    <header class="topbar">
      <h1 ${R("library.title", "Title “Podcasts”")}>Podcasts</h1>
      <div class="actions">
        ${iconBtn("search", "library.search", "Search button")}
        ${iconBtn("more", "library.menu", "Overflow menu (sort, layout, …)")}
      </div>
    </header>
    <div class="grid" ${R("library.grid", "Podcast grid")}>
      ${PODCASTS.map((p) => `
        <button class="tile" ${R("library.tile", "Podcast tile")} data-action="open-podcast" data-pid="${p.id}">
          ${art(p)}
          ${p.unplayed ? `<span class="badge" ${R("library.badge", "Unplayed count badge")}>${p.unplayed}</span>` : ""}
        </button>`).join("")}
    </div>
  </div>`;
}

function podcast(pid) {
  const p = podById[pid];
  const eps = Object.values(EPISODES).filter((e) => e.pid === pid && e.id !== state.nowId).sort((a, b) => b.date - a.date);
  const visible = eps.filter((e) => state.showPlayed || !e.played);
  const playedCount = eps.filter((e) => e.played).length;
  const sel = state.selectMode;
  return `
  ${sel ? `
  <div class="selbar" ${R("select.bar", "Multi-select action bar")}>
    ${iconBtn("back", "select.exit", "Exit selection", "exit-select")}
    <span class="count">${state.selected.size}</span>
    ${iconBtn("x", "select.removeDownload", "Remove download")}
    ${iconBtn("archive", "select.archive", "Archive selected", "select-played")}
    ${iconBtn("checkCircle", "select.markPlayed", "Mark selected as played", "select-played")}
    ${iconBtn("listPlus", "select.addToQueue", "Add selected to Up Next", "select-queue")}
    ${iconBtn("more", "select.menu", "Selection overflow menu")}
  </div>` : ""}
  <div class="scroll" data-scroll="podcast-${pid}" style="--art-hue:${p.hue}">
    <div class="hero">
      <div class="toprow">
        <button class="roundbtn" ${R("podcast.back", "Back button")} data-action="back">${icon("back")}</button>
      </div>
      <div ${R("podcast.art", "Podcast artwork")}>${art(p)}</div>
      <div class="meta" ${R("podcast.meta", "Category · author line")}>${esc(p.category)} · <a>${esc(p.author)}</a></div>
      <h2 ${R("podcast.title", "Podcast title (tap to collapse details)")}>${esc(p.title)} ${icon("chevronUp", 20)}</h2>
      <div class="rating" ${R("podcast.rating", "Star rating")}>${"★★★★☆"} <b>4.7</b> (4.3K)</div>
      <div class="podactions">
        <span class="sub" ${R("podcast.subscribed", "Subscribed indicator / unsubscribe")}>${icon("check", 20)}</span>
        ${iconBtn("settings", "podcast.settings", "Podcast settings (auto-queue, skip, effects)", "noop")}
      </div>
    </div>
    <p class="desc" ${R("podcast.description", "Podcast description")}>${esc(p.title)}: a placeholder description of the show. Hosts, topics and the general vibe go here, a few lines at most.</p>
    <div class="infocard" ${R("podcast.infoCard", "Info card (author, website, schedule)")}>
      <div class="row link" ${R("podcast.info.author", "Author link")}>${icon("mic")} ${esc(p.author)}</div>
      <div class="row link" ${R("podcast.info.website", "Website link")}>${icon("link")} example.com</div>
      <div class="row" ${R("podcast.info.schedule", "Next episode estimate")}>${icon("clock")} Next episode Wednesday</div>
    </div>
    <div class="section-title" ${R("podcast.episodesHeading", "Heading “Episodes”")} style="margin-top:8px">Episodes</div>
    <div class="searchrow">
      <label class="searchfield" ${R("podcast.episodeSearch", "Search episodes field")}>${icon("search", 20)}<input placeholder="Search episodes"></label>
      ${iconBtn("more", "podcast.episodeMenu", "Episode list menu (sort, filter)")}
    </div>
    <div class="countrow" ${R("podcast.countRow", "Episode count + show played toggle")}>
      <span>${eps.length} episodes · ${playedCount} played</span>
      <button data-action="toggle-played">${state.showPlayed ? "Hide played" : "Show played"}</button>
    </div>
    ${visible.map((e) => `
      <div class="ep ${e.played ? "played" : ""} ${state.selected.has(e.id) ? "selected" : ""}" ${R("episode.row", "Episode row")} data-ep="${e.id}" data-action="${sel ? "toggle-select" : "noop"}" data-msg="Episode details">
        ${sel ? `<span class="check">${state.selected.has(e.id) ? icon("check", 16) : ""}</span>` : ""}
        <div class="body">
          <div class="date" ${R("episode.date", "Episode date")}>${dateStr(e.date)}</div>
          <div class="title" ${R("episode.title", "Episode title")}>${esc(e.title)}</div>
          <div class="sub">
            ${e.downloaded ? `<span class="dl" ${R("episode.downloaded", "Downloaded indicator")}>${icon("downloaded", 18)}</span>` : ""}
            <span ${R("episode.duration", "Episode duration")}>${e.played ? "Played" : mins(e.dur - e.pos)}</span>
          </div>
        </div>
        ${sel ? "" : `<button class="playcircle" ${R("episode.play", "Episode play button")} data-action="play-ep" data-ep="${e.id}">${icon("play", 18)}</button>`}
      </div>`).join("")}
  </div>`;
}

function upnext() {
  const n = now();
  const total = state.queue.reduce((s, id) => s + EPISODES[id].dur - EPISODES[id].pos, 0);
  return `
  <div class="scroll" data-scroll="upnext">
    <header class="topbar">
      <h1 ${R("upnext.title", "Title “Up Next”")}>Up Next</h1>
      <div class="actions">
        ${iconBtn("trash", "upnext.clear", "Clear queue")}
        ${iconBtn("more", "upnext.menu", "Up Next overflow menu")}
      </div>
    </header>
    ${n ? `
    <div class="section-title">Now playing</div>
    <div class="nowcard" ${R("upnext.nowPlaying", "Now playing card")} data-action="open-player" style="--art-hue:${podById[n.pid].hue}">
      ${art(podById[n.pid])}
      <div class="body" style="flex:1;min-width:0"><div class="t" style="font-weight:600">${esc(n.title)}</div><div class="s" style="color:var(--color-text-secondary)">${esc(podById[n.pid].title)} · ${mins(n.dur - n.pos)} left</div></div>
    </div>` : ""}
    <div class="section-title" ${R("upnext.summary", "Queue summary (count + total time)")}><span>Next · ${state.queue.length} episodes</span><span>${mins(total)}</span></div>
    ${state.queue.map((id) => { const e = EPISODES[id], p = podById[e.pid]; return `
      <div class="qrow" ${R("upnext.row", "Queue row")} data-action="play-ep" data-ep="${id}">
        ${art(p, "sm")}
        <div class="body"><div class="t">${esc(e.title)}</div><div class="s">${esc(p.title)} · ${mins(e.dur - e.pos)}</div></div>
        <span class="grip" ${R("upnext.dragHandle", "Drag handle (reorder)")}>${icon("grip")}</span>
      </div>`; }).join("")}
  </div>`;
}

function discover() {
  return `
  <div class="scroll" data-scroll="discover">
    <header class="topbar"><h1 ${R("discover.title", "Title “Discover”")}>Discover</h1></header>
    <div class="searchrow" style="padding-right:16px">
      <label class="searchfield" ${R("discover.search", "Podcast search (iTunes)")}>${icon("search", 20)}<input placeholder="Search podcasts or paste RSS URL"></label>
    </div>
    <div ${R("discover.import", "Import OPML button")}><button class="menurow" data-action="noop" data-msg="Import OPML">${icon("file")}<span class="grow">Import OPML</span>${icon("chevronRight", 20)}</button></div>
    <div ${R("discover.trending", "Trending section")}>
      <div class="section-title">Trending</div>
      <div class="hscroll">${PODCASTS.slice(13, 20).map((p) => art(p)).join("")}</div>
    </div>
    <div ${R("discover.featured", "Featured podcast card")}>
      <div class="section-title">Featured</div>
      <div class="featured">${art(PODCASTS[10])}<div><b>${PODCASTS[10].title}</b><p style="color:var(--color-text-secondary);font:var(--text-label);margin-top:4px">Stories of mistakes, and what we can learn from them.</p></div></div>
    </div>
    <div ${R("discover.categories", "Categories")}>
      <div class="section-title">Categories</div>
      <div class="chips">${["News", "History", "Comedy", "Science", "Technology", "True Crime", "Society", "Kids"].map((c) => `<span class="chip">${c}</span>`).join("")}</div>
    </div>
  </div>`;
}

function profile() {
  return `
  <div class="scroll" data-scroll="profile">
    <div class="subbar" style="background:var(--color-surface)">
      ${iconBtn("gift", "profile.gift", "Gift / referral button")}
      <span style="flex:1"></span>
      ${iconBtn("inbox", "profile.inbox", "Inbox / notifications")}
      ${iconBtn("settings", "profile.settings", "Settings", "open-settings")}
    </div>
    <div class="avatar" ${R("profile.avatar", "Avatar")}>${icon("user", 56)}</div>
    <div class="center" ${R("profile.name", "Account name / email")}>you@example.com</div>
    <div class="center" style="margin-top:14px"><button class="outlinebtn" ${R("profile.account", "Account button")} data-action="noop" data-msg="Account">Account</button></div>
    <div class="trio" ${R("profile.stats", "Stats summary (podcasts, listened, saved)")}>
      <div><b>${PODCASTS.length}</b><span>Podcasts</span></div>
      <div><b>290</b><span>Days listened</span></div>
      <div><b>57</b><span>Days saved</span></div>
    </div>
    <div class="banner" ${R("profile.banner", "Year-in-review banner")}><h3>Playback 2026 is here!</h3><p>Discover your listening stats, which kind of listener you are, and more.</p></div>
    ${[["chart", "Stats", "profile.row.stats", "open-stats"], ["download", "Downloads", "profile.row.downloads"], ["file", "Files", "profile.row.files"], ["settings", "Settings", "profile.row.settings", "open-settings"]]
      .map(([ic, t, id, a]) => `<button class="menurow" ${R(id, `Row “${t}”`)} data-action="${a || "noop"}" data-msg="${t}">${icon(ic)}<span class="grow">${t}</span></button>`).join("")}
  </div>`;
}

function stats() {
  const COLORS = ["#33363b", "#2f5266", "#2f6f8f", "#3593c2", "#3cb6f0"];
  const WEEKS = 20;
  let cells = "";
  for (let i = 0; i < 7 * WEEKS; i++) {
    const lvl = Math.floor(Math.abs((Math.sin(i * 12.9898) * 43758.5453) % 1) * 5);
    cells += `<span class="cell" style="background:${COLORS[lvl]}"></span>`;
  }
  const months = [["Aug", 1], ["Sep", 6], ["Oct", 10], ["Nov", 14], ["Dec", 19]];
  const saved = [["forward", "Skipping", "7d 2h", "stats.saved.skipping"], ["gauge", "Variable speed", "41d 4h", "stats.saved.speed"],
    ["scissors", "Trim silence", "7d 17h", "stats.saved.silence"], ["shuffle", "Auto skipping (intros/outros)", "1d 2h", "stats.saved.autoskip"]];
  return `
  <div class="subbar">${iconBtn("back", "stats.back", "Back", "back")}<h2>Stats</h2></div>
  <div class="scroll" data-scroll="stats">
    <div class="stathero" ${R("stats.hero", "Total listening time headline")}>
      <p>You've listened for</p>
      <b>290 days 5 hours</b>
      <p class="fun" ${R("stats.funFact", "Fun fact line")}>During which time you shed 243,653,190 skin cells. Eww!</p>
    </div>
    <div class="heat" ${R("stats.heatmap", "Listening activity heatmap")}>
      <div class="section-title" style="padding:8px 0">Listening activity</div>
      <div class="heatwrap">
        <div class="weekdays"><span></span><span>Tue</span><span></span><span>Thu</span><span></span><span>Sat</span><span></span></div>
        <div>
          <div class="months" style="grid-template-columns:repeat(${WEEKS},12px)">${months.map(([m, c]) => `<span style="grid-column:${c}">${m}</span>`).join("")}</div>
          <div class="grid7">${cells}</div>
        </div>
      </div>
      <div class="legend">Less ${COLORS.map((c) => `<span class="cell" style="background:${c}"></span>`).join("")} More</div>
    </div>
    <div class="section-title">Time saved by</div>
    <div class="statcards">
      ${saved.map(([ic, t, v, id]) => `<div class="statcard" ${R(id, `Saved by ${t.toLowerCase()}`)}>${icon(ic, 22, 'style="color:var(--color-accent)"')}<b>${v}</b><span>${t}</span></div>`).join("")}
    </div>
    <div class="statcard total" ${R("stats.saved.total", "Total time saved")}><span>Total saved</span><b>57 days 3 hours</b></div>
  </div>`;
}

function settings() {
  const rows = [
    ["settings", "General", "settings.general"], ["bell", "Notifications", "settings.notifications"], ["user", "Appearance", "settings.appearance"],
    ["file", "Storage & data use", "settings.storage"], ["archive", "Auto archive", "settings.autoArchive"], ["download", "Auto download", "settings.autoDownload"],
    ["listPlus", "Auto add to Up Next", "settings.autoQueue"], ["volume", "Headphone controls", "settings.headphones"], ["refresh", "Import & export OPML", "settings.opml"],
    ["clock", "Restore from local history", "settings.restore"], ["more", "Advanced", "settings.advanced"], ["lock", "Privacy", "settings.privacy"], ["info", "About", "settings.about"],
  ];
  return `
  <div class="subbar">${iconBtn("back", "settings.back", "Back", "back")}<h2>Settings</h2></div>
  <div class="scroll" data-scroll="settings">
    ${rows.map(([ic, t, id]) => `<button class="menurow" ${R(id, `Settings: ${t}`)} data-action="noop" data-msg="${t}">${icon(ic)}<span class="grow">${t}</span></button>`).join("")}
  </div>`;
}

// ---------------------------------------------------------------- chrome & overlays
function chrome(active) {
  const n = now();
  const tabs = [["library", "grid", "Podcasts"], ["discover", "search", "Discover"], ["upnext", "upnext", "Up Next"], ["profile", "user", "Profile"]];
  return `
  <div class="chrome">
    ${n ? `
    <div class="mini" ${R("mini.player", "Mini player")} style="--art-hue:${podById[n.pid].hue}">
      <button ${R("mini.art", "Mini player artwork (opens player)")} data-action="open-player">${art(podById[n.pid])}</button>
      <div class="controls">
        <button ${R("mini.skipBack", "Mini player skip back")} data-action="skip-back">${icon("rewind", 26)}</button>
        <button class="playbtn" ${R("mini.play", "Mini player play/pause")} data-action="toggle-play">${icon(state.playing ? "pause" : "play", 24)}</button>
        <button ${R("mini.skipFwd", "Mini player skip forward")} data-action="skip-fwd">${icon("forward", 26)}</button>
      </div>
      <button class="queuebadge" ${R("mini.queue", "Mini player queue badge")} data-action="tab" data-tab="upnext"><b>${state.queue.length}</b>${icon("list")}</button>
      <span class="progress js-progress" ${R("mini.progress", "Mini player progress line")} style="width:${(n.pos / n.dur) * 100}%"></span>
    </div>` : ""}
    <nav class="nav" ${R("nav.bar", "Bottom navigation")}>
      ${tabs.map(([k, ic, l]) => `<button class="${active === k ? "active" : ""}" ${R(`nav.tab.${k}`, `Tab “${l}”`)} data-action="tab" data-tab="${k}">${icon(ic)}<span>${l}</span></button>`).join("")}
    </nav>
  </div>`;
}

function player() {
  const n = now(); if (!n) return "";
  const p = podById[n.pid], f = fx(n.pid);
  let body;
  if (state.playerTab === "playing") {
    body = `
      <div ${R("player.art", "Player artwork")} style="margin-top:auto">${art(p, "bigart")}</div>
      <div class="eptitle" ${R("player.title", "Episode title")}>${esc(n.title)}</div>
      <div class="podname" ${R("player.podcast", "Podcast name")}>${esc(p.title)}</div>
      <div ${R("player.scrubber", "Scrubber + times")}>
        <input type="range" class="scrubber js-scrub" min="0" max="${n.dur}" value="${n.pos}">
        <div class="times"><span class="js-elapsed">${fmt(n.pos)}</span><span class="js-remaining">-${fmt(n.dur - n.pos)}</span></div>
      </div>
      <div class="transport">
        <button class="skip" ${R("player.skipBack", "Skip back button")} data-action="skip-back">${icon("rewind")}<b>${skipBackOf(n.pid)}</b></button>
        <button class="bigplay" ${R("player.play", "Play/pause button")} data-action="toggle-play">${icon(state.playing ? "pause" : "play", 40)}</button>
        <button class="skip" ${R("player.skipFwd", "Skip forward button")} data-action="skip-fwd">${icon("forward")}<b>${skipFwdOf(n.pid)}</b></button>
      </div>
      <div class="toolbar" ${R("player.toolbar", "Player toolbar")}>
        ${iconBtn("gauge", "player.effects", "Playback effects button", "open-effects", `style="color:var(--color-toggle)"`)}
        ${iconBtn("sleep", "player.sleep", "Sleep timer")}
        ${iconBtn("more", "player.menu", "Player overflow menu")}
      </div>`;
  } else if (state.playerTab === "details") {
    body = `<div class="detailstext" ${R("player.details", "Episode show notes")}><h3 style="color:var(--color-text);margin-bottom:8px">${esc(n.title)}</h3>Show notes for this episode. Links, chapter list, sponsors and credits appear here as rich text from the feed.</div>`;
  } else {
    body = `<div class="empty" ${R("player.bookmarksEmpty", "Bookmarks empty state")}>${icon("star", 32)}<p>No bookmarks yet. Bookmark a moment to come back to it later.</p></div>`;
  }
  return `
  <div class="player" style="--art-hue:${p.hue}" data-screen="player" ${R("screen.player", "Full player screen")}>
    <div class="statusbar">${statusIcons()}</div>
    <div class="tabs">
      ${iconBtn("chevronDown", "player.collapse", "Collapse player", "close-player")}
      ${[["playing", "Playing"], ["details", "Details"]].map(([k, l]) =>
        `<button class="tab ${state.playerTab === k ? "active" : ""}" ${R(`player.tab.${k}`, `Player tab “${l}”`)} data-action="player-tab" data-tab="${k}">${l}</button>`).join("")}
      <span class="spacer"></span>
      <button class="queuebadge" ${R("player.queue", "Queue badge (opens Up Next)")} data-action="tab" data-tab="upnext"><b>${state.queue.length}</b>${icon("list")}</button>
    </div>
    <div class="body">${body}</div>
    ${state.effectsOpen ? effects(n, p, f) : ""}
  </div>`;
}

function effects(n, p, f) {
  const scope = state.effectsScope;
  return `
  <div class="scrim" data-action="close-effects"></div>
  <div class="sheet" data-screen="effects" ${R("screen.effects", "Playback effects sheet")}>
    <div class="handle"></div>
    <h3 ${R("effects.title", "Sheet title")}>Playback Effects</h3>
    <div class="seg" ${R("effects.scope", "All podcasts / This podcast switch")}>
      <button class="${scope === "all" ? "active" : ""}" data-action="fx-scope" data-scope="all">All podcasts</button>
      <button class="${scope === "this" ? "active" : ""}" data-action="fx-scope" data-scope="this">This podcast</button>
    </div>
    <div class="fxrow" ${R("effects.speed", "Speed control")}>
      ${icon("gauge")}<div class="grow line"><span class="name">Speed</span>
      <span class="stepper"><button class="circ" data-action="fx-speed" data-d="-0.1">${icon("minus", 16)}</button><span class="val">${f.speed.toFixed(1).replace(".", ",")}x</span><button class="circ" data-action="fx-speed" data-d="0.1">${icon("plus", 16)}</button></span></div>
    </div>
    <div class="fxrow" ${R("effects.trim", "Trim silence")}>
      ${icon("scissors")}<div class="grow">
        <div class="line"><span class="name">Trim Silence</span><button class="toggle ${f.trimOn ? "on" : ""}" data-action="fx-toggle" data-key="trimOn"></button></div>
        ${f.trimOn ? `<div class="seg" ${R("effects.trimLevel", "Trim level (Mild/Medium/Mad Max)")}>${[["mild", "Mild"], ["medium", "Medium"], ["max", "Mad Max"]].map(([k, l]) => `<button class="${f.trim === k ? "active" : ""}" data-action="fx-trim" data-level="${k}">${l}</button>`).join("")}</div>` : ""}
        <div class="hint" ${R("effects.trimSaved", "Time-saved text")}>In total you have saved 11 hours, 3 minutes, 25 seconds using this feature.</div>
      </div>
    </div>
    <div class="fxrow" ${R("effects.boost", "Volume boost")}>
      ${icon("volume")}<div class="grow"><div class="line"><span class="name">Volume Boost</span><button class="toggle ${f.boost ? "on" : ""}" data-action="fx-toggle" data-key="boost"></button></div><div class="hint">Voices sound louder</div></div>
    </div>
  </div>`;
}

function lockscreen() {
  const n = now(); if (!n) return "";
  const p = podById[n.pid], f = fx(n.pid);
  return `
  <div class="lock" style="--art-hue:${p.hue}" data-screen="lockscreen">
    <div class="clock">10:51</div>
    <div class="date">Sunday, 6 December</div>
    <div class="mediacard" ${R("media.card", "System media controls (lock screen / shade)")}>
      <div class="bg"></div>
      <div class="top">
        <span class="appmark" ${R("media.appIcon", "App icon")}>${icon("forward", 30)}</span>
      </div>
      <div class="mid">
        <div style="min-width:0"><div class="t" ${R("media.title", "Episode title")}>${esc(n.title)}</div><div class="p" ${R("media.podcast", "Podcast name")}>${esc(p.title)}</div></div>
        <button class="pausepill" ${R("media.play", "Play/pause")} data-action="toggle-play">${icon(state.playing ? "pause" : "play", 30)}</button>
      </div>
      <div class="bottom">
        <button ${R("media.skipBack", "Skip back (custom action)")} data-action="skip-back">${icon("rewind")}</button>
        <input type="range" class="js-scrub" ${R("media.scrubber", "Scrubber (drag to end = finish)")} min="0" max="${n.dur}" value="${n.pos}">
        <button ${R("media.skipFwd", "Skip forward (custom action)")} data-action="skip-fwd">${icon("forward")}</button>
      </div>
    </div>
    <p class="hint">Android draws this card: the app chooses which buttons appear, not where they sit.<br>Play/pause always gets the big slot. Try dragging the scrubber to the very end.</p>
  </div>`;
}

const statusIcons = () => `<span>10:40</span><span class="sys">${icon("wifi", 16)}${icon("battery", 20)}</span>`;

// ---------------------------------------------------------------- render
const SCREENS = { library, podcast, upnext, discover, profile, stats, settings };
const TAB_OF = { library: "library", podcast: "library", stats: "profile", settings: "profile", upnext: "upnext", discover: "discover", profile: "profile" };
const scrollMemo = {};

function render() {
  const app = document.getElementById("app");
  app.querySelectorAll("[data-scroll]").forEach((el) => (scrollMemo[el.dataset.scroll] = el.scrollTop));
  const t = current();
  const n = now();
  app.innerHTML = `
    <div class="statusbar">${statusIcons()}</div>
    <section class="screen with-chrome" data-screen="${t.screen}" ${R(`screen.${t.screen}`, `${t.screen} screen`)} style="--art-hue:${n ? podById[n.pid].hue : 200}">
      ${SCREENS[t.screen](t.pid)}
      ${chrome(TAB_OF[t.screen])}
    </section>
    ${state.playerOpen ? player() : ""}
    ${state.lock ? lockscreen() : ""}
    ${state.toast ? `<div class="toast">${esc(state.toast)}</div>` : ""}`;
  app.querySelectorAll("[data-scroll]").forEach((el) => (el.scrollTop = scrollMemo[el.dataset.scroll] || 0));
  document.querySelectorAll(".bench .goto").forEach((b) => b.classList.toggle("active", b.dataset.goto === currentGoto()));
}

function currentGoto() {
  if (state.lock) return "lockscreen";
  if (state.playerOpen) return state.effectsOpen ? "effects" : "player";
  if (state.selectMode) return "select";
  return current().screen;
}

// live progress without full re-render
function paintProgress() {
  const n = now(); if (!n) return;
  document.querySelectorAll(".js-progress").forEach((el) => (el.style.width = `${(n.pos / n.dur) * 100}%`));
  document.querySelectorAll(".js-elapsed").forEach((el) => (el.textContent = fmt(n.pos)));
  document.querySelectorAll(".js-remaining").forEach((el) => (el.textContent = `-${fmt(n.dur - n.pos)}`));
  document.querySelectorAll(".js-scrub").forEach((el) => { if (document.activeElement !== el) el.value = n.pos; });
}

let toastTimer;
function toast(msg) {
  state.toast = msg; render();
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { state.toast = null; render(); }, 2200);
}

// ---------------------------------------------------------------- playback model
const FINISH_THRESHOLD = 10; // seconds; see ARCHITECTURE.md §4.4

function finishCurrent(reason) {
  const n = now(); if (!n) return;
  n.played = true; n.pos = 0; n.downloaded = false;
  const p = podById[n.pid];
  if (p.unplayed > 0 && p.unplayed < 99) p.unplayed--;
  const next = state.queue.shift();
  state.nowId = next || null;
  toast(`${reason} · marked played, file deleted${next ? " · playing next" : ""}`);
}

function playEpisode(id) {
  if (id === state.nowId) { state.playing = true; return render(); }
  if (state.nowId) state.queue.unshift(state.nowId); // interrupted episode goes to the top of Up Next
  state.queue = state.queue.filter((q) => q !== id);
  state.nowId = id;
  state.playing = true;
  render();
}

setInterval(() => {
  const n = now();
  if (!state.playing || !n) return;
  n.pos += fx(n.pid).speed;
  if (n.pos >= n.dur) finishCurrent("Episode finished");
  else paintProgress();
}, 1000);

// ---------------------------------------------------------------- events
const ACTIONS = {
  noop: (b) => toast(`${b.dataset.msg || "Action"}: not part of the prototype flow`),
  tab: (b) => { state.stack = [{ screen: b.dataset.tab }]; state.playerOpen = false; state.effectsOpen = false; state.selectMode = false; render(); },
  "open-podcast": (b) => { state.stack.push({ screen: "podcast", pid: b.dataset.pid }); state.selectMode = false; render(); },
  back: () => { if (state.stack.length > 1) state.stack.pop(); state.selectMode = false; render(); },
  "open-stats": () => { state.stack.push({ screen: "stats" }); render(); },
  "open-settings": () => { state.stack.push({ screen: "settings" }); render(); },
  "play-ep": (b) => playEpisode(b.dataset.ep),
  "toggle-play": () => { if (now()) { state.playing = !state.playing; render(); } },
  "skip-back": () => { const n = now(); if (n) { n.pos = Math.max(0, n.pos - skipBackOf(n.pid)); paintProgress(); } },
  "skip-fwd": () => { const n = now(); if (n) { n.pos = Math.min(n.dur, n.pos + skipFwdOf(n.pid)); if (n.pos >= n.dur - FINISH_THRESHOLD) finishCurrent("Skipped to end"); else paintProgress(); } },
  "open-player": () => { if (now()) { state.playerOpen = true; state.playerTab = "playing"; render(); } },
  "close-player": () => { state.playerOpen = false; state.effectsOpen = false; render(); },
  "player-tab": (b) => { state.playerTab = b.dataset.tab; render(); },
  "open-effects": () => { state.effectsOpen = true; render(); },
  "close-effects": () => { state.effectsOpen = false; render(); },
  "fx-scope": (b) => { state.effectsScope = b.dataset.scope; render(); },
  "fx-speed": (b) => editFx((f) => (f.speed = Math.min(3, Math.max(0.5, Math.round((f.speed + +b.dataset.d) * 10) / 10)))),
  "fx-toggle": (b) => editFx((f) => (f[b.dataset.key] = !f[b.dataset.key])),
  "fx-trim": (b) => editFx((f) => (f.trim = b.dataset.level)),
  star: () => { const n = now(); if (n) { n.starred = !n.starred; toast(n.starred ? "Starred" : "Unstarred"); } },
  "toggle-played": () => { state.showPlayed = !state.showPlayed; render(); },
  "toggle-select": (b) => { const id = b.dataset.ep; state.selected.has(id) ? state.selected.delete(id) : state.selected.add(id); if (!state.selected.size) state.selectMode = false; render(); },
  "exit-select": () => { state.selectMode = false; state.selected.clear(); render(); },
  "select-played": () => { state.selected.forEach((id) => { EPISODES[id].played = true; EPISODES[id].downloaded = false; state.queue = state.queue.filter((q) => q !== id); }); const c = state.selected.size; state.selectMode = false; state.selected.clear(); toast(`${c} marked played`); },
  "select-queue": () => { state.selected.forEach((id) => { if (!state.queue.includes(id) && id !== state.nowId) state.queue.push(id); }); const c = state.selected.size; state.selectMode = false; state.selected.clear(); toast(`${c} added to Up Next`); },
};

function editFx(mut) {
  const n = now(); if (!n) return;
  if (state.effectsScope === "all") mut(state.effects.global);
  else { state.effects.perPodcast[n.pid] ||= { ...state.effects.global }; mut(state.effects.perPodcast[n.pid]); }
  render();
}

let suppressClick = false;
document.addEventListener("click", (e) => {
  if (suppressClick) { suppressClick = false; return; }
  const b = e.target.closest("[data-action]");
  if (b && ACTIONS[b.dataset.action]) ACTIONS[b.dataset.action](b);
});

// long-press an episode row → multi-select
let pressTimer;
document.addEventListener("pointerdown", (e) => {
  const row = e.target.closest(".ep");
  if (!row || state.selectMode || e.target.closest(".playcircle")) return;
  pressTimer = setTimeout(() => { state.selectMode = true; state.selected = new Set([row.dataset.ep]); suppressClick = true; render(); }, 450);
});
["pointerup", "pointerleave", "pointercancel"].forEach((t) => document.addEventListener(t, () => clearTimeout(pressTimer)));

// scrubbing: live preview while dragging, commit on release
document.addEventListener("input", (e) => {
  if (!e.target.classList.contains("js-scrub")) return;
  const n = now(); n.pos = +e.target.value;
  document.querySelectorAll(".js-elapsed").forEach((el) => (el.textContent = fmt(n.pos)));
  document.querySelectorAll(".js-remaining").forEach((el) => (el.textContent = `-${fmt(n.dur - n.pos)}`));
});
document.addEventListener("change", (e) => {
  if (!e.target.classList.contains("js-scrub")) return;
  const n = now();
  e.target.blur();
  if (n.pos >= n.dur - FINISH_THRESHOLD) finishCurrent("Scrubbed to end");
  else paintProgress();
});

// workbench navigation
const GOTO = {
  library: () => ({ stack: [{ screen: "library" }] }),
  podcast: () => ({ stack: [{ screen: "library" }, { screen: "podcast", pid: "more-or-less" }] }),
  select: () => ({ stack: [{ screen: "library" }, { screen: "podcast", pid: "more-or-less" }], selectMode: true, selected: new Set([pick("more-or-less")]) }),
  player: () => ({ playerOpen: true, playerTab: "playing" }),
  effects: () => ({ playerOpen: true, playerTab: "playing", effectsOpen: true }),
  upnext: () => ({ stack: [{ screen: "upnext" }] }),
  discover: () => ({ stack: [{ screen: "discover" }] }),
  profile: () => ({ stack: [{ screen: "profile" }] }),
  stats: () => ({ stack: [{ screen: "profile" }, { screen: "stats" }] }),
  settings: () => ({ stack: [{ screen: "profile" }, { screen: "settings" }] }),
  lockscreen: () => ({ lock: true }),
};
document.querySelector(".bench").addEventListener("click", (e) => {
  const b = e.target.closest(".goto"); if (!b) return;
  e.stopPropagation();
  if (!state.nowId) state.nowId = state.queue.shift() || null;
  Object.assign(state, { lock: false, playerOpen: false, effectsOpen: false, selectMode: false, selected: new Set() }, GOTO[b.dataset.goto]());
  render();
}, true);

render();
