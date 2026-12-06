#!/usr/bin/env python3
"""
Builds a local page for marking the last played episode of every podcast in an OPML export.

    python3 -I tools/opml_picker.py assets/podcasts_opml.xml

Fetches every feed in the OPML, then writes `assets/podstash-opml-picker.html` (gitignored). Open it in a browser,
pick the last episode you played per podcast, and save. The saved OPML carries
`podstash:playedThroughTitle` per podcast (ARCHITECTURE.md §4.6): on import, that episode and everything older are
marked played. Nothing leaves your machine except the feed requests themselves.
"""
import concurrent.futures
import email.utils
import html
import json
import sys
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

USER_AGENT = "podstash/0.1 (Android)"
MAX_EPISODES = 80


def read_opml(path: Path):
    root = ET.parse(path).getroot()
    out = []
    for o in root.iter("outline"):
        url = o.get("xmlUrl")
        if url:
            out.append({"title": o.get("text") or o.get("title") or url, "url": url})
    return out


def fetch(entry):
    try:
        req = urllib.request.Request(entry["url"], headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(req, timeout=30) as r:
            data = r.read()
        root = ET.fromstring(data)
        items = []
        for item in root.iter("item"):
            title = (item.findtext("title") or "").strip()
            if not title or item.find("enclosure") is None:
                continue
            date = item.findtext("pubDate") or ""
            try:
                ts = email.utils.parsedate_to_datetime(date).timestamp()
            except (TypeError, ValueError):
                ts = 0
            items.append({"title": title, "ts": ts})
        items.sort(key=lambda i: i["ts"], reverse=True)
        return {**entry, "episodes": items[:MAX_EPISODES], "total": len(items), "error": None}
    except Exception as e:  # noqa: BLE001 - report any failure per feed
        return {**entry, "episodes": [], "total": 0, "error": f"{type(e).__name__}: {e}"[:160]}


PAGE = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>podstash: last played</title>
<style>
:root{--bg:#1b1c1f;--surface:#26282c;--raised:#2f3136;--divider:#34363b;--text:#f2f3f5;--text2:#a4a8ae;--text3:#6f747b;--accent:#3cb6f0;--danger:#ff5d5d}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);font:400 15px/1.4 Inter,system-ui,sans-serif}
header{position:sticky;top:0;z-index:2;background:var(--bg);border-bottom:1px solid var(--divider);padding:16px 24px;display:flex;gap:16px;align-items:center;flex-wrap:wrap}
h1{font:600 22px/1.2 Inter,system-ui,sans-serif;margin:0;flex:1}
.hint{color:var(--text2);font-size:13px;max-width:720px;padding:12px 24px 0}
button{font:inherit;cursor:pointer;border-radius:999px;border:1px solid var(--divider);background:var(--surface);color:var(--text);padding:8px 16px}
button.primary{background:var(--accent);border-color:var(--accent);color:#0b0c0d;font-weight:600}
main{padding:8px 24px 64px;display:grid;grid-template-columns:repeat(auto-fill,minmax(420px,1fr));gap:16px}
.card{background:var(--surface);border-radius:14px;padding:16px}
.card h2{font:600 16px/1.3 Inter,system-ui,sans-serif;margin:0 0 4px}
.meta{color:var(--text3);font-size:12px;margin-bottom:8px}.err{color:var(--danger);font-size:12px;margin-bottom:8px}
label{display:flex;gap:10px;align-items:baseline;padding:5px 6px;border-radius:8px;cursor:pointer}
label:hover{background:var(--raised)}label.sel{background:color-mix(in srgb,var(--accent) 22%,var(--surface))}
label .d{color:var(--text3);font-size:12px;white-space:nowrap;min-width:84px;font-variant-numeric:tabular-nums}
input[type=radio]{accent-color:var(--accent)}input[type=text]{width:100%;background:var(--raised);border:1px solid var(--divider);color:var(--text);border-radius:8px;padding:6px 10px;font:inherit}
.more{background:none;border:0;color:var(--accent);padding:6px}
.summary{color:var(--text2);font-size:13px}
</style></head><body>
<header><h1>Last played episode per podcast</h1><span class="summary" id="summary"></span>
<button id="save" class="primary">Save OPML</button></header>
<p class="hint">Pick the last episode you finished in each podcast: on import, that episode and everything older are marked played,
newer ones stay unplayed. <b>Nothing played</b> keeps the whole feed unplayed; <b>Everything played</b> marks all current episodes played.
Your choices are remembered in this browser until you save.</p>
<main id="list"></main>
<script>
const FEEDS = __DATA__;
const KEY = "podstash-opml-picker";
let picks = {};
try { picks = JSON.parse(localStorage.getItem(KEY) || "{}"); } catch (e) {}
const esc = s => String(s).replace(/[&<>"]/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]));
const fmt = ts => ts ? new Date(ts * 1000).toLocaleDateString("en-GB", {day:"numeric", month:"short", year:"numeric"}) : "no date";
const expanded = {};

function render() {
  const list = document.getElementById("list");
  list.innerHTML = FEEDS.map((f, i) => {
    const pick = picks[f.url] || {kind: "none"};
    const shown = expanded[i] ? f.episodes : f.episodes.slice(0, 12);
    const opt = (kind, label, value = "", date = "") => {
      const sel = pick.kind === kind && (kind !== "title" || pick.title === value);
      return `<label class="${sel ? "sel" : ""}"><input type="radio" name="f${i}" ${sel ? "checked" : ""}
        data-i="${i}" data-kind="${kind}" data-title="${esc(value)}"><span class="d">${date}</span><span>${label}</span></label>`;
    };
    return `<section class="card"><h2>${esc(f.title)}</h2>
      ${f.error ? `<div class="err">Couldn't load the feed (${esc(f.error)}). Type the episode title below if you know it.</div>`
               : `<div class="meta">${f.total} episodes in the feed</div>`}
      ${opt("none", "<i>Nothing played</i>")}
      ${opt("all", "<i>Everything played</i>")}
      ${shown.map(e => opt("title", esc(e.title), e.title, fmt(e.ts))).join("")}
      ${f.episodes.length > 12 && !expanded[i] ? `<button class="more" data-more="${i}">Show ${f.episodes.length - 12} older episodes</button>` : ""}
      <div style="margin-top:8px"><input type="text" data-custom="${i}" placeholder="…or type an exact episode title"
        value="${pick.kind === "custom" ? esc(pick.title) : ""}"></div></section>`;
  }).join("");
  const n = FEEDS.filter(f => (picks[f.url] || {}).kind && picks[f.url].kind !== "none").length;
  document.getElementById("summary").textContent = `${n} of ${FEEDS.length} podcasts marked`;
}

document.addEventListener("change", e => {
  const t = e.target;
  if (t.matches("input[type=radio]")) {
    const f = FEEDS[+t.dataset.i];
    picks[f.url] = {kind: t.dataset.kind, title: t.dataset.title};
  } else if (t.matches("[data-custom]")) {
    const f = FEEDS[+t.dataset.custom];
    picks[f.url] = t.value.trim() ? {kind: "custom", title: t.value.trim()} : {kind: "none"};
  } else return;
  try { localStorage.setItem(KEY, JSON.stringify(picks)); } catch (err) {}
  render();
});
document.addEventListener("click", e => {
  const m = e.target.closest("[data-more]");
  if (m) { expanded[+m.dataset.more] = true; render(); }
});

document.getElementById("save").addEventListener("click", () => {
  const x = s => String(s).replace(/[&<>"]/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]));
  const lines = FEEDS.map(f => {
    const p = picks[f.url] || {kind: "none"};
    let attr = "";
    if (p.kind === "title" || p.kind === "custom") attr = ` podstash:playedThroughTitle="${x(p.title)}"`;
    if (p.kind === "all") attr = ` podstash:playedThrough="${new Date().toISOString().slice(0, 10)}"`;
    return `    <outline type="rss" text="${x(f.title)}" xmlUrl="${x(f.url)}"${attr} />`;
  });
  const opml = `<?xml version="1.0" encoding="UTF-8"?>\\n<opml xmlns:podstash="https://podstash.app/ns/1.0" version="2.0">\\n` +
    `  <head><title>podstash</title></head>\\n  <body>\\n${lines.join("\\n")}\\n  </body>\\n</opml>\\n`;
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([opml], {type: "text/x-opml"}));
  a.download = "podstash.opml";
  a.click();
});
render();
</script></body></html>
"""


def main():
    src = Path(sys.argv[1])
    out = src.parent / "podstash-opml-picker.html"
    entries = read_opml(src)
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        feeds = list(pool.map(fetch, entries))
    failed = [f["title"] for f in feeds if f["error"]]
    data = json.dumps(feeds, ensure_ascii=False).replace("</", "<\\/")
    out.write_text(PAGE.replace("__DATA__", data), encoding="utf-8")
    print(f"{len(feeds)} podcasts, {len(failed)} failed: {failed}")
    print(f"wrote {out}")


if __name__ == "__main__":
    main()
