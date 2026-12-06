/*
 * podstash review overlay.
 * Any element with data-id (and ideally data-label) can be removed or commented on.
 * Decisions are keyed by data-id, so removing a repeated element (e.g. every unplayed badge)
 * removes all instances. Rules are applied via generated CSS, so they survive app re-renders.
 *
 * Keys: R = toggle review mode, H = show/hide removed elements, Esc = close popover.
 */
(() => {
  const API = "/api/feedback";
  const LS_KEY = "podstash-review-fallback";
  let decisions = {};
  let reviewOn = false;
  let showRemoved = false;
  let connected = false;
  let current = null; // element under the popover

  // ---------- DOM scaffold ----------
  const root = document.createElement("div");
  root.id = "rv-root";
  root.innerHTML = `
    <div id="rv-highlight"></div>
    <div id="rv-tip"></div>
    <div id="rv-pop"></div>
    <div id="rv-panel"></div>
    <div id="rv-bar">
      <span id="rv-status" title="server status"></span>
      <button id="rv-toggle" title="Toggle review mode (R)">Review: off</button>
      <button id="rv-removed" title="Show removed elements (H)">Show removed</button>
      <button id="rv-list">Decisions (0)</button>
    </div>`;
  document.addEventListener("DOMContentLoaded", () => document.body.append(root));
  const q = (s) => root.querySelector(s);
  const rules = document.createElement("style");
  rules.id = "rv-rules";
  document.head.append(rules);

  // the review UI itself and anything marked data-rv-ignore (e.g. the prototype's screen switcher) stay clickable
  const inUi = (el) => el && el.closest && el.closest("#rv-root, [data-rv-ignore]");
  const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const sel = (id) => `[data-id="${CSS.escape(id)}"]`;
  const labelOf = (el) => el.dataset.label || el.dataset.id;
  const screenOf = (el) => el.closest("[data-screen]")?.dataset.screen || "global";

  // ---------- persistence ----------
  async function load() {
    try {
      const r = await fetch(API, { cache: "no-store" });
      if (!r.ok) throw new Error(r.status);
      decisions = (await r.json()).decisions || {};
      connected = true;
    } catch {
      connected = false;
      try { decisions = JSON.parse(localStorage.getItem(LS_KEY) || "{}"); } catch { decisions = {}; }
    }
    apply();
  }

  async function persist(id, decision) {
    if (decision) decisions[id] = decision; else delete decisions[id];
    apply();
    if (connected) {
      try {
        const r = await fetch(API, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ id, decision }) });
        if (!r.ok) throw new Error(r.status);
        decisions = (await r.json()).decisions || decisions;
        apply();
        return;
      } catch { connected = false; }
    }
    try { localStorage.setItem(LS_KEY, JSON.stringify(decisions)); } catch {}
    apply();
  }

  // ---------- rendering ----------
  function apply() {
    let css = "";
    for (const [id, d] of Object.entries(decisions)) {
      if (d.action === "remove") {
        css += showRemoved
          ? `${sel(id)}{opacity:.35!important;outline:2px dashed #ff5d5d!important;outline-offset:-2px}\n`
          : `${sel(id)}{display:none!important}\n`;
      } else if (d.action === "comment") {
        css += `body.rv-on ${sel(id)}{outline:2px dashed #ffb020!important;outline-offset:-2px}\n`;
      }
    }
    rules.textContent = css;
    const status = q("#rv-status");
    if (status) {
      status.className = connected ? "ok" : "off";
      status.title = connected ? "Connected: decisions are saved to design/feedback/" : "Not connected to design/server.py: decisions are only kept in this browser";
      q("#rv-toggle").textContent = `Review: ${reviewOn ? "on" : "off"}`;
      q("#rv-toggle").classList.toggle("on", reviewOn);
      q("#rv-removed").classList.toggle("on", showRemoved);
      q("#rv-list").textContent = `Decisions (${Object.keys(decisions).length})`;
      if (q("#rv-panel").style.display === "block") renderPanel();
    }
  }

  function renderPanel() {
    const entries = Object.entries(decisions).sort((a, b) => (a[1].screen || "").localeCompare(b[1].screen || "") || a[0].localeCompare(b[0]));
    const section = (action, title) => {
      const items = entries.filter(([, d]) => d.action === action);
      return `<h4>${title} (${items.length})</h4>` + (items.length ? items.map(([id, d]) => `
        <div class="item">
          <div class="grow">
            <span class="tag ${action}">${action}</span> <b>${esc(d.label)}</b><br>
            <code>${esc(id)}</code> · ${esc(d.screen)}
            ${d.note ? `<div class="note">${esc(d.note)}</div>` : ""}
          </div>
          <button data-rv-restore="${esc(id)}">Restore</button>
        </div>`).join("") : `<div class="item">none</div>`);
    };
    q("#rv-panel").innerHTML = section("remove", "Removed") + section("comment", "Comments");
  }

  function setReview(on) {
    reviewOn = on;
    document.body.classList.toggle("rv-on", on);
    if (!on) { hideHighlight(); closePop(); }
    apply();
  }

  // ---------- highlight ----------
  function targetFrom(el) {
    if (!el || inUi(el)) return null;
    return el.closest("[data-id]");
  }
  function showHighlight(el) {
    const r = el.getBoundingClientRect();
    const h = q("#rv-highlight"), t = q("#rv-tip");
    Object.assign(h.style, { display: "block", left: r.left + "px", top: r.top + "px", width: r.width + "px", height: r.height + "px" });
    const count = document.querySelectorAll(sel(el.dataset.id)).length;
    t.textContent = `${labelOf(el)}${count > 1 ? `  ×${count}` : ""}`;
    t.style.display = "block";
    t.style.left = Math.max(4, r.left) + "px";
    t.style.top = Math.max(4, r.top - 24) + "px";
  }
  function hideHighlight() {
    q("#rv-highlight").style.display = "none";
    q("#rv-tip").style.display = "none";
  }

  // ---------- popover ----------
  function openPop(el, x, y) {
    current = el;
    const id = el.dataset.id;
    const d = decisions[id];
    const crumbs = [];
    let p = el.parentElement?.closest("[data-id]");
    while (p) { crumbs.push(p); p = p.parentElement?.closest("[data-id]"); }
    const count = document.querySelectorAll(sel(id)).length;
    const pop = q("#rv-pop");
    pop.innerHTML = `
      <h4>${esc(labelOf(el))}</h4>
      <div class="meta"><code>${esc(id)}</code> · ${esc(screenOf(el))}${count > 1 ? ` · ${count} instances` : ""}</div>
      ${crumbs.length ? `<div class="crumbs">Select parent: ${crumbs.map((c, i) => `<button data-rv-crumb="${i}">${esc(labelOf(c))}</button>`).join("")}</div>` : ""}
      ${d ? `<div class="current">Current: <b>${d.action}</b>${d.note ? `: ${esc(d.note)}` : ""}</div>` : ""}
      <textarea id="rv-note" placeholder="Optional note: why, or what should change instead">${esc(d?.note || "")}</textarea>
      <div class="row">
        <button class="danger" data-rv-act="remove">Remove</button>
        <button class="warn" data-rv-act="comment">Comment only</button>
        ${d ? `<button data-rv-act="restore">Restore</button>` : ""}
        <button data-rv-act="cancel">Cancel</button>
      </div>`;
    pop._crumbs = crumbs;
    pop.style.display = "block";
    const w = 340, h = pop.offsetHeight;
    pop.style.left = Math.min(window.innerWidth - w - 8, Math.max(8, x + 12)) + "px";
    pop.style.top = Math.min(window.innerHeight - h - 8, Math.max(8, y + 12)) + "px";
    pop.querySelector("#rv-note").focus();
  }
  function closePop() { q("#rv-pop").style.display = "none"; current = null; }

  // ---------- events ----------
  const block = (e) => {
    if (!reviewOn || inUi(e.target)) return;
    e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
  };
  ["pointerdown", "mousedown", "pointerup", "mouseup", "touchstart", "dblclick", "contextmenu", "input", "change", "submit"]
    .forEach((t) => window.addEventListener(t, block, true));

  window.addEventListener("click", (e) => {
    if (inUi(e.target)) return handleUiClick(e);
    if (!reviewOn) return;
    block(e);
    const el = targetFrom(e.target);
    if (el) openPop(el, e.clientX, e.clientY);
  }, true);

  window.addEventListener("mousemove", (e) => {
    if (!reviewOn || q("#rv-pop").style.display === "block") return;
    const el = targetFrom(e.target);
    if (el) showHighlight(el); else hideHighlight();
  }, true);

  function handleUiClick(e) {
    const b = e.target.closest("button");
    if (!b) return;
    if (b.id === "rv-toggle") return setReview(!reviewOn);
    if (b.id === "rv-removed") { showRemoved = !showRemoved; return apply(); }
    if (b.id === "rv-list") {
      const p = q("#rv-panel");
      p.style.display = p.style.display === "block" ? "none" : "block";
      return apply();
    }
    if (b.dataset.rvRestore) return persist(b.dataset.rvRestore, null);
    if (b.dataset.rvCrumb != null) {
      const el = q("#rv-pop")._crumbs[+b.dataset.rvCrumb];
      const r = q("#rv-pop").getBoundingClientRect();
      showHighlight(el);
      return openPop(el, r.left - 12, r.top - 12);
    }
    const act = b.dataset.rvAct;
    if (!act || !current) return;
    if (act === "cancel") { closePop(); return; }
    const id = current.dataset.id;
    if (act === "restore") persist(id, null);
    else persist(id, { action: act, label: labelOf(current), screen: screenOf(current), note: q("#rv-note").value.trim() });
    closePop();
    hideHighlight();
  }

  window.addEventListener("keydown", (e) => {
    const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement?.tagName);
    if (e.key === "Escape") { closePop(); return; }
    if (typing || e.metaKey || e.ctrlKey || e.altKey) return;
    if (e.key === "r" || e.key === "R") setReview(!reviewOn);
    if (e.key === "h" || e.key === "H") { showRemoved = !showRemoved; apply(); }
  });

  // re-fetch when the tab regains focus (e.g. the agent edited feedback.json)
  window.addEventListener("focus", () => { if (connected) load(); });
  load();
})();
