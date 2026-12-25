import {
  COLLECTIONS, signInGoogle, signOutGoogle, watchAuth,
  subscribeAllCollections, upsertDoc, removeDoc, batchUpsertDocs
} from "./firebase-sync.js";
import {
  DEFAULT_FIRMS, ALL_FIRMS_ID, ALL_SITES, CHANGELOG,
  currentMonthKey, esc, sitesForFirm, allSitesList, detectAllAlerts
} from "./engines.js";
import {
  renderHome, renderSiteCommand, renderCrew, openEmployeeDetail,
  renderSalarySheets, renderSlips
} from "./modules-core.js";
import {
  renderAdvances, renderBankPayout, renderRatesAndUploads,
  renderLifecycle, renderPpeLog, renderHiringBoard, renderHrLetters
} from "./modules-ops.js";
import {
  renderRaBills, renderSiteProfit, renderDeductionRules, renderChallan,
  renderClraRegisters, renderComplianceVault, renderIncidents,
  renderBonusGratuity, renderSettings
} from "./modules-admin.js";

const state = Object.fromEntries(COLLECTIONS.map((c) => [c, []]));
let user = null;
let unsubAll = null;
let route = "home";
let firmId = ALL_FIRMS_ID;
let site = ALL_SITES;
let month = currentMonthKey();
let syncStatus = "connecting";
let loadedCols = new Set();
let theme = localStorage.getItem("crewbook_theme") || "system";

const applyTheme = (mode) => {
  theme = mode;
  localStorage.setItem("crewbook_theme", mode);
  document.documentElement.setAttribute("data-theme", mode);
  const btn = document.querySelector("#btn-theme-cycle");
  if (btn) btn.textContent = `Theme: ${mode[0].toUpperCase() + mode.slice(1)}`;
};

const getFirms = () => {
  const byId = new Map(DEFAULT_FIRMS.map((f) => [f.id, { ...f }]));
  for (const p of state.profile) {
    byId.set(p.id, { ...(byId.get(p.id) || {}), ...p });
  }
  return [...byId.values()];
};

const syncText = () => {
  if (syncStatus === "error") return "Sync issue — check permissions";
  if (syncStatus === "online") return `Live synced (${COLLECTIONS.length} collections)`;
  return `Connecting… (${loadedCols.size}/${COLLECTIONS.length})`;
};

const updateSyncPill = () => {
  const el = document.querySelector("#sync-indicator");
  if (!el) return;
  el.className = `sync-pill ${syncStatus === "online" ? "online" : syncStatus === "error" ? "error" : ""}`;
  el.querySelector("span:last-child").textContent = syncStatus === "online" ? "Synced live" : syncStatus === "error" ? "Sync error" : `Syncing ${loadedCols.size}/${COLLECTIONS.length}`;
};

const toast = (msg, kind = "") => {
  const root = document.querySelector("#toast-root");
  if (!root) return;
  const div = document.createElement("div");
  div.className = `toast ${kind}`;
  div.textContent = msg;
  root.appendChild(div);
  setTimeout(() => div.remove(), 3400);
};

const openModal = (html) => {
  const root = document.querySelector("#modal-root");
  const panel = document.querySelector("#modal-panel");
  panel.innerHTML = html;
  root.classList.remove("hidden");
  root.onclick = (e) => { if (e.target === root) closeModal(); };
};
const closeModal = () => document.querySelector("#modal-root").classList.add("hidden");

const printHtml = (html) => {
  const root = document.querySelector("#print-root");
  root.innerHTML = html;
  window.print();
};

const openAffectedWorkers = (alert) => {
  const workers = alert.affectedWorkers || [];
  if (!workers.length) {
    navigate(alert.route);
    return;
  }
  openModal(`
    <div class="row-between" style="margin-bottom:10px">
      <div>
        <h3 style="margin:0">${esc(alert.title)}</h3>
        <div class="small muted">${esc(alert.subtitle || "")} • ${workers.length} worker${workers.length === 1 ? "" : "s"}</div>
      </div>
      <button class="btn btn-sm" id="aw-close">Close</button>
    </div>
    <div style="max-height:55vh;overflow-y:auto;border:1px solid var(--border);border-radius:12px">
      ${workers.map((w) => `<div class="list-row clickable" data-aw-emp="${esc(w.employeeId)}">
        <div>
          <div class="bold">${esc(w.fullName)} <span class="mono small muted">${esc(w.empCode || "")}</span></div>
          <div class="small muted">${esc(w.siteLocation || "")}${w.firmName ? ` • ${esc(w.firmName)}` : ""}</div>
        </div>
        <span class="pill ${alert.severity === "CRITICAL" ? "err" : "warn"}">${esc(w.reason)}</span>
      </div>`).join("")}
    </div>
    <div class="row" style="justify-content:flex-end;margin-top:12px">
      <button class="btn btn-primary" id="aw-go">${esc(alert.actionLabel || "Open Tool")}</button>
    </div>
  `);
  document.querySelector("#aw-close").onclick = closeModal;
  document.querySelector("#aw-go").onclick = () => { closeModal(); navigate(alert.route); };
  document.querySelectorAll("[data-aw-emp]").forEach((row) => {
    row.onclick = () => {
      closeModal();
      openEmployeeDetail(ctx, row.dataset.awEmp);
    };
  });
};

const openChangelogModal = () => {
  const latest = CHANGELOG[0];
  openModal(`
    <div class="row-between" style="margin-bottom:10px">
      <div>
        <h3 style="margin:0">CrewBook v${esc(latest.versionName)} (Build ${latest.versionCode})</h3>
        <div class="small muted">Desktop Web Companion • Live two-way Firestore sync</div>
      </div>
      <button class="btn btn-sm" id="cl-close">Close</button>
    </div>
    <div class="changelog-box">
      ${CHANGELOG.map((r) => `<div class="changelog-entry">
        <div class="row-between"><strong class="mono">v${esc(r.versionName)} (Build ${r.versionCode})</strong><span class="small muted">${esc(r.date)}</span></div>
        <ul>${r.changes.map((c) => `<li>${esc(c)}</li>`).join("")}</ul>
      </div>`).join("")}
    </div>
    <div class="small muted" style="text-align:center;margin-top:6px">Scroll inside box to view all ${CHANGELOG.length} releases</div>
  `);
  document.querySelector("#cl-close").onclick = closeModal;
};

const saveDoc = async (col, id, data) => {
  if (!user) throw new Error("Not signed in");
  const isExisting = state[col].some((d) => d.id === id);
  return upsertDoc(user.uid, col, id, data, isExisting);
};
const deleteDoc = async (col, id) => {
  if (!user) throw new Error("Not signed in");
  return removeDoc(user.uid, col, id);
};
const batchSave = async (col, items) => {
  if (!user) throw new Error("Not signed in");
  const existingSet = new Set(state[col].map((d) => d.id));
  return batchUpsertDocs(user.uid, col, items, existingSet);
};

const ctx = {
  state,
  get firmId() { return firmId; },
  get site() { return site; },
  get month() { return month; },
  get theme() { return theme; },
  get user() { return user; },
  firms: getFirms,
  syncText,
  setTheme: applyTheme,
  setScope(fid, st) {
    firmId = fid || ALL_FIRMS_ID;
    site = st || ALL_SITES;
    populateTopbar();
    renderRoute();
  },
  navigate,
  saveDoc,
  deleteDoc,
  batchSave,
  openModal,
  closeModal,
  openAffectedWorkers,
  toast,
  printHtml,
  signOut: () => signOutGoogle()
};

const ROUTE_META = {
  home: { title: "Executive Home", render: (el) => renderHome(el, ctx) },
  site_command: { title: "Site Command Center", render: (el) => renderSiteCommand(el, ctx) },
  crew: { title: "Crew Directory", render: (el) => renderCrew(el, ctx) },
  sheets: { title: "Salary Sheets", render: (el) => renderSalarySheets(el, ctx) },
  slips: { title: "Salary Slips", render: (el) => renderSlips(el, ctx) },
  lifecycle: { title: "Worker Lifecycle & F&F", render: (el) => renderLifecycle(el, ctx) },
  hr_letters: { title: "HR Letters & Gate Passes", render: (el) => renderHrLetters(el, ctx) },
  hiring: { title: "Client Hiring Board", render: (el) => renderHiringBoard(el, ctx) },
  ppe: { title: "PPE & Uniform Log", render: (el) => renderPpeLog(el, ctx) },
  advances: { title: "Advance & Bulk Payout", render: (el) => renderAdvances(el, ctx) },
  bank: { title: "Bank NEFT Payout", render: (el) => renderBankPayout(el, ctx) },
  rates: { title: "Daily & OT Rate Sync", render: (el) => renderRatesAndUploads(el, ctx, "rates") },
  uploads: { title: "Mandays & OT Upload", render: (el) => renderRatesAndUploads(el, ctx, "uploads") },
  ra_bills: { title: "Client RA Bills", render: (el) => renderRaBills(el, ctx) },
  profit: { title: "Site Expenses & Profit", render: (el) => renderSiteProfit(el, ctx) },
  rules: { title: "Statutory Rules (2026)", render: (el) => renderDeductionRules(el, ctx) },
  challan: { title: "Statutory Challan", render: (el) => renderChallan(el, ctx) },
  clra: { title: "CLRA Audit Registers", render: (el) => renderClraRegisters(el, ctx) },
  compliance: { title: "Compliance & Calendar", render: (el) => renderComplianceVault(el, ctx) },
  incidents: { title: "HSE Safety Register", render: (el) => renderIncidents(el, ctx) },
  bonus: { title: "Bonus & Gratuity", render: (el) => renderBonusGratuity(el, ctx) },
  settings: { title: "Firms & Settings", render: (el) => renderSettings(el, ctx) }
};

function renderSidebar() {
  const today = new Date().toISOString().slice(0, 10);
  const limit30 = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const activeCrew = state.employees.filter((e) => e.employmentStatus !== "INACTIVE").length;
  const openFnf = state.exit_settlements.filter((f) => f.settlementStatus === "PENDING").length;
  const portalPend = state.employees.filter((e) => (e.employmentStatus === "INACTIVE" || e.dateOfExit) && ((e.uanNumber && !e.epfoExitMarked) || (e.esiNumber && !e.esicExitMarked))).length;
  const unretPpe = state.ppe_issues.filter((p) => p.status === "ISSUED").length;
  const openReqs = state.job_requisitions.filter((r) => r.status !== "FILLED" && r.status !== "CLOSED").length;
  const unpaidSlips = state.salary_slips.filter((s) => s.monthYear === month && s.paymentStatus === "PENDING").length;
  const overdueRa = state.client_ra_bills.filter((b) => b.status !== "PAID" && b.dueDate && b.dueDate < today).length;
  const expDocs = state.compliance_records.filter((r) => r.status !== "FILED" && r.expiryDate && r.expiryDate <= limit30).length;
  const openInc = state.site_incidents.filter((i) => i.status !== "CLOSED").length;
  const critAlerts = detectAllAlerts(state, firmId, site, month, "ACTUAL").filter((a) => a.severity === "CRITICAL").length;

  const groups = [
    {
      label: "Core Operations",
      items: [
        ["home", "Home", critAlerts ? `${critAlerts}` : "", critAlerts ? "danger" : ""],
        ["site_command", "Site Command", "", ""],
        ["crew", "Crew", `${activeCrew}`, ""],
        ["sheets", "Salary Sheets", "", ""],
        ["slips", "Salary Slips", unpaidSlips ? `${unpaidSlips}` : "", unpaidSlips ? "warn" : ""]
      ]
    },
    {
      label: "People & Lifecycle",
      items: [
        ["lifecycle", "Lifecycle & F&F", (openFnf + portalPend) ? `${openFnf + portalPend}` : "", (openFnf + portalPend) ? "warn" : ""],
        ["hr_letters", "HR Letters & Gate Pass", "", ""],
        ["hiring", "Hiring Board", openReqs ? `${openReqs}` : "", ""],
        ["ppe", "PPE & Uniform Log", unretPpe ? `${unretPpe}` : "", ""]
      ]
    },
    {
      label: "Advances & Payouts",
      items: [
        ["advances", "Advances & Bulk Pay", "", ""],
        ["bank", "Bank NEFT Payout", "", ""],
        ["rates", "Rate Sync (Excel)", "", ""],
        ["uploads", "Mandays & OT Upload", "", ""]
      ]
    },
    {
      label: "Client & Billing",
      items: [
        ["ra_bills", "Client RA Bills", overdueRa ? `${overdueRa}` : "", overdueRa ? "danger" : ""],
        ["profit", "Expenses & Profit", "", ""]
      ]
    },
    {
      label: "Statutory & Safety",
      items: [
        ["rules", "Statutory Rules", "", ""],
        ["challan", "Statutory Challan", "", ""],
        ["clra", "CLRA Registers", "", ""],
        ["compliance", "Compliance Vault", expDocs ? `${expDocs}` : "", expDocs ? "warn" : ""],
        ["incidents", "HSE Safety Register", openInc ? `${openInc}` : "", openInc ? "danger" : ""],
        ["bonus", "Bonus & Gratuity", "", ""],
        ["settings", "Firms & Settings", "", ""]
      ]
    }
  ];

  const nav = document.querySelector("#sidebar-nav");
  nav.innerHTML = groups.map((g) => `
    <div class="nav-group-label">${esc(g.label)}</div>
    ${g.items.map(([id, label, badge, bcls]) => `
      <button class="nav-item ${route === id ? "active" : ""}" data-nav="${id}">
        <span>${esc(label)}</span>
        ${badge ? `<span class="nav-badge ${bcls}">${esc(badge)}</span>` : ""}
      </button>
    `).join("")}
  `).join("");

  nav.querySelectorAll("[data-nav]").forEach((btn) => {
    btn.onclick = () => {
      document.querySelector("#sidebar").classList.remove("open");
      navigate(btn.dataset.nav);
    };
  });
}

function populateTopbar() {
  const firms = getFirms();
  const firmSel = document.querySelector("#global-firm");
  firmSel.innerHTML = `<option value="${ALL_FIRMS_ID}">All Firms</option>` + firms.map((f) => `<option value="${esc(f.id)}">${esc(f.companyName)}</option>`).join("");
  firmSel.value = firms.some((f) => f.id === firmId) ? firmId : ALL_FIRMS_ID;

  const siteList = firmId === ALL_FIRMS_ID
    ? allSitesList(firms, state.employees)
    : sitesForFirm(firms.find((f) => f.id === firmId), state.employees);
  const siteSel = document.querySelector("#global-site");
  siteSel.innerHTML = `<option value="${ALL_SITES}">All Sites</option>` + siteList.map((s) => `<option value="${esc(s)}">${esc(s)}</option>`).join("");
  if (site !== ALL_SITES && !siteList.includes(site)) site = ALL_SITES;
  siteSel.value = site;

  document.querySelector("#global-month").value = month;
}

function navigate(next) {
  if (!ROUTE_META[next]) next = "home";
  route = next;
  window.location.hash = next;
  renderSidebar();
  renderRoute();
}

let renderQueued = false;
function scheduleRefresh() {
  if (renderQueued) return;
  renderQueued = true;
  requestAnimationFrame(() => {
    renderQueued = false;
    populateTopbar();
    renderSidebar();
    const activeEl = document.activeElement;
    const isTypingInForm = activeEl && ["INPUT", "TEXTAREA", "SELECT"].includes(activeEl.tagName) && document.querySelector("#page-content")?.contains(activeEl);
    const modalOpen = !document.querySelector("#modal-root")?.classList.contains("hidden");
    if (!isTypingInForm && !modalOpen) renderRoute();
  });
}

function renderRoute() {
  const meta = ROUTE_META[route] || ROUTE_META.home;
  document.querySelector("#page-title").textContent = meta.title;
  const content = document.querySelector("#page-content");
  meta.render(content);
}

// Boot
applyTheme(theme);
document.querySelector("#btn-theme-cycle").onclick = () => {
  const order = ["system", "light", "dark"];
  applyTheme(order[(order.indexOf(theme) + 1) % order.length]);
};
document.querySelector("#btn-version-badge").onclick = openChangelogModal;
document.querySelector("#btn-mobile-menu").onclick = () => document.querySelector("#sidebar").classList.toggle("open");
document.querySelector("#global-firm").onchange = (e) => { firmId = e.target.value; site = ALL_SITES; populateTopbar(); renderSidebar(); renderRoute(); };
document.querySelector("#global-site").onchange = (e) => { site = e.target.value; renderSidebar(); renderRoute(); };
document.querySelector("#global-month").onchange = (e) => { if (e.target.value) { month = e.target.value; renderSidebar(); renderRoute(); } };

document.querySelector("#btn-google-signin").onclick = async () => {
  const errEl = document.querySelector("#auth-error");
  errEl.classList.add("hidden");
  try {
    await signInGoogle();
  } catch (err) {
    errEl.textContent = err.message || "Google Sign-In failed. Ensure this domain is added to Firebase Console → Authentication → Settings → Authorized domains.";
    errEl.classList.remove("hidden");
  }
};

window.addEventListener("hashchange", () => {
  const h = window.location.hash.replace(/^#/, "");
  if (h && ROUTE_META[h] && h !== route) navigate(h);
});

watchAuth((u) => {
  user = u;
  if (unsubAll) { unsubAll(); unsubAll = null; }
  loadedCols = new Set();

  if (!u) {
    document.querySelector("#app-shell").classList.add("hidden");
    document.querySelector("#auth-view").classList.remove("hidden");
    return;
  }

  document.querySelector("#auth-view").classList.add("hidden");
  document.querySelector("#app-shell").classList.remove("hidden");
  const initialHash = window.location.hash.replace(/^#/, "");
  if (initialHash && ROUTE_META[initialHash]) route = initialHash;

  syncStatus = "connecting";
  updateSyncPill();
  populateTopbar();
  renderSidebar();
  renderRoute();

  unsubAll = subscribeAllCollections(
    u.uid,
    (colName, docs) => {
      state[colName] = docs;
      loadedCols.add(colName);
      if (loadedCols.size >= COLLECTIONS.length) syncStatus = "online";
      updateSyncPill();
      scheduleRefresh();
    },
    (colName, err) => {
      console.error(`Firestore sync error on ${colName}:`, err);
      syncStatus = "error";
      updateSyncPill();
      toast(`Sync issue on ${colName}: ${err.message}`, "err");
    }
  );
});
